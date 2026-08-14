package com.cinema.payment.service;
import com.cinema.payment.entity.Payment;
import com.cinema.payment.repository.PaymentRepository;
import com.cinema.payment.enums.PaymentStatus;

import com.cinema.booking.entity.Booking;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.common.DatabaseHelper;
import com.cinema.common.entity.SeatStatusHistory;
import com.cinema.common.repository.SeatStatusHistoryRepository;
import com.cinema.exception.ConflictException;
import com.cinema.payment.entity.Payment;
import com.cinema.payment.repository.PaymentRepository;
import com.cinema.payment.enums.PaymentStatus;
import com.cinema.payment.dto.PaymentResponse;
import com.cinema.payment.gateway.GatewayStatus;
import com.cinema.payment.gateway.PaymentGateway;
import com.cinema.payment.gateway.PaymentGatewayResult;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import com.cinema.sse.service.SeatEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.*;

@Service
public class PaymentService {
    
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final ShowtimeSeatRepository showtimeSeatRepository;
    private final SeatStatusHistoryRepository seatStatusHistoryRepository;
    private final PaymentGateway paymentGateway;
    private final TransactionTemplate transactionTemplate;
    private final SeatEventPublisher seatEventPublisher;
    
    // Custom executor for mock gateway to avoid ForkJoinPool limits and allow timeouts
    private final ExecutorService gatewayExecutor = Executors.newFixedThreadPool(20);

    public PaymentService(PaymentRepository paymentRepository,
                          BookingRepository bookingRepository,
                          ShowtimeSeatRepository showtimeSeatRepository,
                          SeatStatusHistoryRepository seatStatusHistoryRepository,
                          PaymentGateway paymentGateway,
                          SeatEventPublisher seatEventPublisher,
                          PlatformTransactionManager transactionManager) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.showtimeSeatRepository = showtimeSeatRepository;
        this.seatStatusHistoryRepository = seatStatusHistoryRepository;
        this.paymentGateway = paymentGateway;
        this.seatEventPublisher = seatEventPublisher;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public PaymentResponse processPayment(Long bookingId, String idempotencyKey, String method) {
        return transactionTemplate.execute(status -> {
            // STEP 1: Lock Booking completely blocks double-clicks, concurrent retries, or job cancellation races
            Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                    .orElseThrow(() -> new ConflictException("Booking not found"));
            
            // STEP 2: Idempotency check. Returns existing payment immediately if found, bypassing further validation.
            Optional<Payment> existingOpt = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (existingOpt.isPresent()) {
                return mapToResponse(existingOpt.get());
            }

            // STEP 3: Validate booking status
            if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.FAILED) {
                throw new ConflictException("Booking is not in PENDING or FAILED state");
            }

            // STEP 4: Re-check seat validity (Lock order: Booking -> Seats)
            List<ShowtimeSeat> seats = showtimeSeatRepository.findByBookingIdForUpdate(bookingId);
            for (ShowtimeSeat seat : seats) {
                if (seat.getStatus() != ShowtimeSeatStatus.HELD) {
                    throw new ConflictException("One or more seats are no longer HELD");
                }
            }

            // STEP 5: Save a new Payment record with status PENDING
            Payment payment = new Payment();
            payment.setBooking(booking);
            payment.setIdempotencyKey(idempotencyKey);
            payment.setAmount(booking.getTotalAmount());
            payment.setCurrency("VND");
            payment.setMethod(method);
            payment.setStatus(PaymentStatus.PENDING);
            payment.setCreatedAt(Instant.now());
            payment.setUpdatedAt(Instant.now());

            try {
                payment = paymentRepository.saveAndFlush(payment);
            } catch (DataIntegrityViolationException e) {
                if (DatabaseHelper.isDuplicateKeyError(e)) {
                    // Fallback for extreme race condition where client reused the same idempotency key for DIFFERENT bookings.
                    // If it was the same booking, it would have been caught by Step 2 since Step 1 locks the booking.
                    return mapToResponse(paymentRepository.findByIdempotencyKey(idempotencyKey)
                            .orElseThrow(() -> e));
                }
                throw e;
            }

            // STEP 6: Gateway Call (Synchronous with timeout inside the transaction)
            PaymentGatewayResult result;
            try {
                final BigDecimal chargeAmount = booking.getTotalAmount();
                CompletableFuture<PaymentGatewayResult> future = CompletableFuture.supplyAsync(
                        () -> paymentGateway.charge(chargeAmount, method), gatewayExecutor);
                
                // Configured tighter timeout for test scenarios like SIMULATE_TIMEOUT
                result = future.get(2, TimeUnit.SECONDS); 
            } catch (TimeoutException e) {
                result = new PaymentGatewayResult(GatewayStatus.TIMEOUT, null);
            } catch (Exception e) {
                log.error("Gateway error: ", e);
                result = new PaymentGatewayResult(GatewayStatus.FAILED, null);
            }

            // STEP 7: Process Result
            if (result.getStatus() == GatewayStatus.SUCCESS) {
                payment.setStatus(PaymentStatus.SUCCESS);
                payment.setGatewayTransactionId(result.getTxnId());
                
                booking.setStatus(BookingStatus.PAID);
                booking.setUpdatedAt(Instant.now());
                
                for (ShowtimeSeat seat : seats) {
                    seat.setStatus(ShowtimeSeatStatus.BOOKED);
                    showtimeSeatRepository.save(seat);
                    
                    SeatStatusHistory history = new SeatStatusHistory();
                    history.setShowtimeSeat(seat);
                    history.setFromStatus(ShowtimeSeatStatus.HELD);
                    history.setToStatus(ShowtimeSeatStatus.BOOKED);
                    history.setReason("PAYMENT_SUCCESS");
                    history.setActorUser(booking.getUser());
                    history.setCreatedAt(Instant.now());
                    seatStatusHistoryRepository.save(history);
                }
                
                List<Long> seatIds = seats.stream().map(ShowtimeSeat::getId).toList();
                seatEventPublisher.publishSeatEvent(booking.getShowtime().getId(), seatIds, ShowtimeSeatStatus.BOOKED);
            } else {
                payment.setStatus(result.getStatus() == GatewayStatus.TIMEOUT ? PaymentStatus.TIMEOUT : PaymentStatus.FAILED);
                booking.setStatus(BookingStatus.FAILED);
                booking.setUpdatedAt(Instant.now());
                // Explicitly leaves seats untouched (HELD)
            }
            
            payment.setUpdatedAt(Instant.now());
            payment = paymentRepository.save(payment);
            bookingRepository.save(booking);

            return mapToResponse(payment);
        });
    }

    private PaymentResponse mapToResponse(Payment payment) {
        PaymentResponse response = new PaymentResponse();
        response.setId(payment.getId());
        response.setBookingId(payment.getBooking().getId());
        response.setIdempotencyKey(payment.getIdempotencyKey());
        response.setAmount(payment.getAmount());
        response.setCurrency(payment.getCurrency());
        response.setMethod(payment.getMethod());
        response.setStatus(payment.getStatus().name());
        response.setGatewayTransactionId(payment.getGatewayTransactionId());
        response.setCreatedAt(payment.getCreatedAt());
        response.setUpdatedAt(payment.getUpdatedAt());
        return response;
    }
}
