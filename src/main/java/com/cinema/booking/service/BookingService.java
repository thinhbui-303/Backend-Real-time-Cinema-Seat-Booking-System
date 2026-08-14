package com.cinema.booking.service;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.entity.BookingSeat;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.repository.BookingSeatRepository;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.booking.entity.BookingSeatId;

import com.cinema.auth.repository.UserRepository;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.entity.BookingSeat;
import com.cinema.booking.entity.BookingSeatId;
import com.cinema.booking.repository.BookingSeatRepository;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.booking.dto.BookingResponse;
import com.cinema.booking.dto.BookingStaffRequest;
import com.cinema.exception.ConflictException;
import com.cinema.exception.ForbiddenException;
import com.cinema.exception.ResourceNotFoundException;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.hold.service.HoldService;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.cinema.booking.dto.BookingHistoryResponse;
import com.cinema.booking.dto.BookingDetailResponse;
import com.cinema.booking.dto.BookingSeatResponse;
import com.cinema.cancellation.repository.BookingCancellationRepository;
import com.cinema.cancellation.entity.BookingCancellation;
import com.cinema.cancellation.enums.RefundStatus;
import com.cinema.common.entity.SeatStatusHistory;
import com.cinema.common.repository.SeatStatusHistoryRepository;
import com.cinema.sse.service.SeatEventPublisher;
import java.util.stream.Collectors;
import java.util.ArrayList;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final BookingSeatRepository bookingSeatRepository;
    private final HoldRepository holdRepository;
    private final ShowtimeSeatRepository showtimeSeatRepository;
    private final UserRepository userRepository;
    private final HoldService holdService;
    private final TransactionTemplate transactionTemplate;
    private final BookingCancellationRepository cancellationRepository;
    private final SeatStatusHistoryRepository seatStatusHistoryRepository;
    private final SeatEventPublisher seatEventPublisher;

    public BookingService(BookingRepository bookingRepository,
                          BookingSeatRepository bookingSeatRepository,
                          HoldRepository holdRepository,
                          ShowtimeSeatRepository showtimeSeatRepository,
                          UserRepository userRepository,
                          HoldService holdService,
                          BookingCancellationRepository cancellationRepository,
                          SeatStatusHistoryRepository seatStatusHistoryRepository,
                          SeatEventPublisher seatEventPublisher,
                          PlatformTransactionManager transactionManager) {
        this.bookingRepository = bookingRepository;
        this.bookingSeatRepository = bookingSeatRepository;
        this.holdRepository = holdRepository;
        this.showtimeSeatRepository = showtimeSeatRepository;
        this.userRepository = userRepository;
        this.holdService = holdService;
        this.cancellationRepository = cancellationRepository;
        this.seatStatusHistoryRepository = seatStatusHistoryRepository;
        this.seatEventPublisher = seatEventPublisher;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public BookingResponse createBookingFromHold(Long customerUserId, Long createdByUserId, Long holdId, String idempotencyKey) {
        Optional<Booking> existingOpt = bookingRepository.findByUserIdAndIdempotencyKey(customerUserId, idempotencyKey);
        if (existingOpt.isPresent()) {
            return mapToResponse(existingOpt.get());
        }

        return transactionTemplate.execute(status -> {
            Hold hold = holdRepository.findByIdForUpdate(holdId)
                    .orElseThrow(() -> new ResourceNotFoundException("Hold not found"));

            if (!hold.getUser().getId().equals(customerUserId)) {
                throw new ForbiddenException("Cannot create booking from another user's hold");
            }

            if (hold.getStatus() != HoldStatus.ACTIVE) {
                throw new ConflictException("Hold is no longer active");
            }

            if (hold.getExpiresAt().isBefore(Instant.now()) || hold.getExpiresAt().equals(Instant.now())) {
                throw new ConflictException("Hold has expired");
            }

            List<ShowtimeSeat> seats = showtimeSeatRepository.findByHoldIdForUpdate(holdId);
            
            BigDecimal totalAmount = BigDecimal.ZERO;
            for (ShowtimeSeat seat : seats) {
                if (seat.getStatus() != ShowtimeSeatStatus.HELD) {
                    throw new ConflictException("One or more seats are no longer held");
                }
                totalAmount = totalAmount.add(seat.getPrice());
            }

            Booking booking = new Booking();
            booking.setPublicId(UUID.randomUUID().toString());
            booking.setUser(userRepository.findById(customerUserId).orElseThrow());
            booking.setCreatedByUser(userRepository.findById(createdByUserId).orElseThrow());
            booking.setShowtime(hold.getShowtime());
            booking.setTotalAmount(totalAmount);
            booking.setStatus(BookingStatus.PENDING);
            booking.setIdempotencyKey(idempotencyKey);
            booking.setCreatedAt(Instant.now());
            booking.setUpdatedAt(Instant.now());

            booking = bookingRepository.save(booking);

            for (ShowtimeSeat seat : seats) {
                BookingSeat bs = new BookingSeat();
                bs.setId(new BookingSeatId(booking.getId(), seat.getId()));
                bs.setBooking(booking);
                bs.setShowtimeSeat(seat);
                bs.setPriceAtBooking(seat.getPrice());
                bookingSeatRepository.save(bs);
            }

            hold.setStatus(HoldStatus.CONSUMED);
            hold.setUpdatedAt(Instant.now());
            holdRepository.save(hold);

            // Seat status remains HELD

            return mapToResponse(booking);
        });
    }

    public BookingResponse createBookingByStaff(Long staffUserId, BookingStaffRequest request) {
        Optional<Booking> existingOpt = bookingRepository.findByUserIdAndIdempotencyKey(request.getCustomerUserId(), request.getIdempotencyKey());
        if (existingOpt.isPresent()) {
            return mapToResponse(existingOpt.get());
        }

        String internalHoldKey = "staff-hold-" + UUID.randomUUID().toString();
        
        HoldRequest holdReq = new HoldRequest();
        holdReq.setShowtimeId(request.getShowtimeId());
        holdReq.setShowtimeSeatIds(request.getShowtimeSeatIds());
        holdReq.setIdempotencyKey(internalHoldKey);
        
        HoldResponse holdRes = holdService.createHold(request.getCustomerUserId(), holdReq);
        
        return createBookingFromHold(request.getCustomerUserId(), staffUserId, holdRes.getId(), request.getIdempotencyKey());
    }

    private BookingResponse mapToResponse(Booking booking) {
        BookingResponse res = new BookingResponse();
        res.setId(booking.getId());
        res.setPublicId(booking.getPublicId());
        res.setUserId(booking.getUser().getId());
        res.setCreatedByUserId(booking.getCreatedByUser().getId());
        res.setShowtimeId(booking.getShowtime().getId());
        res.setTotalAmount(booking.getTotalAmount());
        res.setStatus(booking.getStatus().name());
        res.setIdempotencyKey(booking.getIdempotencyKey());
        res.setCreatedAt(booking.getCreatedAt());
        return res;
    }
    public Page<BookingHistoryResponse> getBookingHistory(Long userId, Pageable pageable) {
        Page<Booking> bookings = bookingRepository.findByUserId(userId, pageable);
        return bookings.map(b -> {
            BookingHistoryResponse res = new BookingHistoryResponse();
            res.setId(b.getId());
            res.setPublicId(b.getPublicId());
            res.setShowtimeId(b.getShowtime().getId());
            res.setMovieTitle(b.getShowtime().getMovie().getTitle());
            res.setTotalAmount(b.getTotalAmount());
            res.setStatus(b.getStatus().name());
            res.setCreatedAt(b.getCreatedAt());
            return res;
        });
    }

    public BookingDetailResponse getBookingDetail(Long bookingId, Long userId) {
        Booking booking = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
                
        if (!booking.getUser().getId().equals(userId)) {
            throw new ForbiddenException("Not authorized to view this booking");
        }

        BookingDetailResponse res = new BookingDetailResponse();
        res.setId(booking.getId());
        res.setPublicId(booking.getPublicId());
        res.setShowtimeId(booking.getShowtime().getId());
        res.setMovieTitle(booking.getShowtime().getMovie().getTitle());
        res.setTotalAmount(booking.getTotalAmount());
        res.setStatus(booking.getStatus().name());
        res.setCreatedAt(booking.getCreatedAt());

        List<BookingSeat> seats = bookingSeatRepository.findByBookingId(bookingId);
        List<BookingSeatResponse> seatResponses = seats.stream().map(bs -> {
            BookingSeatResponse sr = new BookingSeatResponse();
            sr.setSeatCode(bs.getShowtimeSeat().getSeat().getSeatCode());
            sr.setPriceAtBooking(bs.getPriceAtBooking());
            return sr;
        }).collect(Collectors.toList());

        res.setSeats(seatResponses);
        return res;
    }

    public void cancelBooking(Long bookingId, Long userId) {
        // Initial non-locking fetch for 404/403 validation
        Booking bookingInit = bookingRepository.findByIdWithDetails(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (!bookingInit.getUser().getId().equals(userId)) {
            throw new ForbiddenException("Not authorized to cancel this booking");
        }

        // Fast path for idempotency without locking
        if (bookingInit.getStatus() == BookingStatus.CANCELLED) {
            return;
        }
        if (bookingInit.getStatus() == BookingStatus.PAID) {
            throw new ConflictException("Cannot cancel a PAID booking");
        }

        transactionTemplate.executeWithoutResult(status -> {
            // Lock Booking first
            Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

            if (booking.getStatus() == BookingStatus.CANCELLED) {
                return;
            }
            if (booking.getStatus() == BookingStatus.PAID) {
                throw new ConflictException("Cannot cancel a PAID booking");
            }

            booking.setStatus(BookingStatus.CANCELLED);
            booking.setUpdatedAt(Instant.now());
            bookingRepository.save(booking);

            // Lock Seats
            List<ShowtimeSeat> seats = showtimeSeatRepository.findByBookingIdForUpdate(bookingId);
            List<Long> seatIds = new ArrayList<>();
            for (ShowtimeSeat seat : seats) {
                if (seat.getStatus() != ShowtimeSeatStatus.HELD) {
                    throw new ConflictException("Seat is not in HELD status, cannot cancel");
                }
                
                seat.setStatus(ShowtimeSeatStatus.AVAILABLE);
                seat.setUpdatedAt(Instant.now());
                showtimeSeatRepository.save(seat);
                seatIds.add(seat.getId());

                SeatStatusHistory history = new SeatStatusHistory();
                history.setShowtimeSeat(seat);
                history.setFromStatus(ShowtimeSeatStatus.HELD);
                history.setToStatus(ShowtimeSeatStatus.AVAILABLE);
                history.setReason("BOOKING_CANCELLED");
                history.setActorUser(userRepository.findById(userId).orElseThrow());
                history.setCreatedAt(Instant.now());
                seatStatusHistoryRepository.save(history);
            }

            BookingCancellation cancellation = new BookingCancellation();
            cancellation.setBooking(booking);
            cancellation.setCancelledByUser(userRepository.findById(userId).orElseThrow());
            cancellation.setReason("Cancelled by customer");
            cancellation.setRefundStatus(RefundStatus.NOT_APPLICABLE);
            cancellation.setRefundAmount(null);
            cancellation.setCreatedAt(Instant.now());
            cancellationRepository.save(cancellation);

            // Publish SSE after commit via publisher logic
            if (!seatIds.isEmpty()) {
                seatEventPublisher.publishSeatEvent(booking.getShowtime().getId(), seatIds, ShowtimeSeatStatus.AVAILABLE);
            }
        });
    }
}