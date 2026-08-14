package com.cinema.hold.service;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.entity.HoldSeat;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.hold.repository.HoldSeatRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.entity.HoldSeatId;

import com.cinema.auth.entity.User;
import com.cinema.auth.repository.UserRepository;
import com.cinema.common.entity.SeatStatusHistory;
import com.cinema.common.repository.SeatStatusHistoryRepository;
import com.cinema.exception.BadRequestException;
import com.cinema.exception.ForbiddenException;
import com.cinema.exception.ResourceInUseException;
import com.cinema.exception.ResourceNotFoundException;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.hold.entity.HoldSeat;
import com.cinema.hold.entity.HoldSeatId;
import com.cinema.hold.repository.HoldSeatRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.showtime.entity.Showtime;
import com.cinema.showtime.enums.ShowtimeStatus;
import com.cinema.showtime.repository.ShowtimeRepository;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.sse.service.SeatEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;

@Service
public class HoldService {

    private static final Logger log = LoggerFactory.getLogger(HoldService.class);
    private static final int MAX_SEATS_PER_HOLD = 8;
    private static final int MAX_ACTIVE_HOLDS_PER_SHOWTIME = 1;

    private final HoldRepository holdRepository;
    private final HoldSeatRepository holdSeatRepository;
    private final ShowtimeSeatRepository showtimeSeatRepository;
    private final UserRepository userRepository;
    private final ShowtimeRepository showtimeRepository;
    private final SeatStatusHistoryRepository seatStatusHistoryRepository;
    private final BookingRepository bookingRepository;
    private final TransactionTemplate transactionTemplate;
    private final SeatEventPublisher seatEventPublisher;

    public HoldService(HoldRepository holdRepository,
                       HoldSeatRepository holdSeatRepository,
                       ShowtimeSeatRepository showtimeSeatRepository,
                       UserRepository userRepository,
                       ShowtimeRepository showtimeRepository,
                       SeatStatusHistoryRepository seatStatusHistoryRepository,
                       BookingRepository bookingRepository,
                       SeatEventPublisher seatEventPublisher,
                       PlatformTransactionManager transactionManager) {
        this.holdRepository = holdRepository;
        this.holdSeatRepository = holdSeatRepository;
        this.showtimeSeatRepository = showtimeSeatRepository;
        this.userRepository = userRepository;
        this.showtimeRepository = showtimeRepository;
        this.seatStatusHistoryRepository = seatStatusHistoryRepository;
        this.bookingRepository = bookingRepository;
        this.seatEventPublisher = seatEventPublisher;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public HoldResponse createHold(Long userId, HoldRequest request) {
        // Step 1: Idempotency Check (OUTSIDE Transaction)
        Optional<Hold> existingOpt = holdRepository.findByUserIdAndIdempotencyKey(userId, request.getIdempotencyKey());
        if (existingOpt.isPresent()) {
            Hold existing = existingOpt.get();
            if (existing.getStatus() == HoldStatus.ACTIVE && existing.getExpiresAt().isAfter(Instant.now())) {
                return mapToResponse(existing, request.getShowtimeSeatIds());
            }
        }

        // Step 2: BR-010 Limits Validation (App Layer)
        if (request.getShowtimeSeatIds().size() > MAX_SEATS_PER_HOLD) {
            throw new BadRequestException("Cannot hold more than " + MAX_SEATS_PER_HOLD + " seats");
        }
        long activeHolds = holdRepository.countByUserIdAndShowtimeIdAndStatus(userId, request.getShowtimeId(), HoldStatus.ACTIVE);
        if (activeHolds >= MAX_ACTIVE_HOLDS_PER_SHOWTIME) {
            throw new BadRequestException("Cannot have more than " + MAX_ACTIVE_HOLDS_PER_SHOWTIME + " active hold per showtime");
        }

        // Step 3: Atomic Transaction
        return transactionTemplate.execute(status -> {
            List<ShowtimeSeat> seats = showtimeSeatRepository.findAllForUpdate(request.getShowtimeId(), request.getShowtimeSeatIds());
            if (seats.size() != request.getShowtimeSeatIds().size()) {
                throw new ResourceNotFoundException("One or more seats not found in showtime");
            }

            // TOCTOU FIX: Check showtime status AFTER acquiring locks on seats
            Showtime latestShowtime = showtimeRepository.findById(request.getShowtimeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Showtime not found"));
            if (latestShowtime.getStatus() == ShowtimeStatus.CANCELLED) {
                throw new BadRequestException("Showtime is cancelled");
            } else if (latestShowtime.getStatus() != ShowtimeStatus.SCHEDULED && latestShowtime.getStatus() != ShowtimeStatus.ONGOING) {
                throw new BadRequestException("Showtime is not active");
            }

            List<Long> conflictedIds = new ArrayList<>();
            for (ShowtimeSeat seat : seats) {
                if (seat.getStatus() != ShowtimeSeatStatus.AVAILABLE) {
                    conflictedIds.add(seat.getSeat().getId());
                }
            }

            if (!conflictedIds.isEmpty()) {
                Optional<Hold> raceExistingOpt = holdRepository.findByUserIdAndIdempotencyKey(userId, request.getIdempotencyKey());
                if (raceExistingOpt.isPresent()) {
                    Hold raceExisting = raceExistingOpt.get();
                    if (raceExisting.getStatus() == HoldStatus.ACTIVE && raceExisting.getExpiresAt().isAfter(Instant.now())) {
                        return mapToResponse(raceExisting, request.getShowtimeSeatIds());
                    }
                }
                throw new ResourceInUseException("Seats are not available: " + conflictedIds);
            }

            User user = userRepository.findById(userId).orElseThrow();
            Showtime showtime = showtimeRepository.findById(request.getShowtimeId()).orElseThrow();

            Hold hold = new Hold();
            hold.setUser(user);
            hold.setShowtime(showtime);
            hold.setIdempotencyKey(request.getIdempotencyKey());
            hold.setStatus(HoldStatus.ACTIVE);
            hold.setExpiresAt(Instant.now().plus(5, ChronoUnit.MINUTES));
            hold.setCreatedAt(Instant.now());
            hold.setUpdatedAt(Instant.now());
            
            hold = holdRepository.save(hold);

            for (ShowtimeSeat seat : seats) {
                seat.setStatus(ShowtimeSeatStatus.HELD);
                showtimeSeatRepository.save(seat);
                
                SeatStatusHistory history = new SeatStatusHistory();
                history.setShowtimeSeat(seat);
                history.setFromStatus(ShowtimeSeatStatus.AVAILABLE);
                history.setToStatus(ShowtimeSeatStatus.HELD);
                history.setActorUser(user);
                history.setCreatedAt(Instant.now());
                seatStatusHistoryRepository.save(history);

                HoldSeat hs = new HoldSeat();
                hs.setId(new HoldSeatId(hold.getId(), seat.getId()));
                hs.setHold(hold);
                hs.setShowtimeSeat(seat);
                holdSeatRepository.save(hs);
            }

            seatEventPublisher.publishSeatEvent(request.getShowtimeId(), request.getShowtimeSeatIds(), ShowtimeSeatStatus.HELD);

            return mapToResponse(hold, request.getShowtimeSeatIds());
        });
    }

    public void releaseExpiredHolds() {
        List<Long> expiredHoldIds = holdRepository.findExpiredActiveIds(Instant.now(), PageRequest.of(0, 100));
        for (Long holdId : expiredHoldIds) {
            try {
                releaseOneHold(holdId, "EXPIRED", null);
            } catch (Exception e) {
                log.error("Failed to release expired hold {}: {}", holdId, e.getMessage(), e);
            }
        }
    }

    public HoldResponse releaseHold(Long userId, Long holdId) {
        return releaseOneHold(holdId, "USER_RELEASED", userId);
    }

    private HoldResponse releaseOneHold(Long holdId, String reason, Long actorUserId) {
        return transactionTemplate.execute(status -> {
            Hold hold = holdRepository.findByIdForUpdate(holdId)
                    .orElseThrow(() -> new ResourceNotFoundException("Hold not found"));

            if (actorUserId != null && !hold.getUser().getId().equals(actorUserId)) {
                throw new ForbiddenException("Cannot release another user's hold");
            }

            if (hold.getStatus() != HoldStatus.ACTIVE && hold.getStatus() != HoldStatus.CONSUMED) {
                // idempotent, already released/expired
                List<Long> sIds = holdRepository.findSeatIdsByHoldId(holdId);
                return mapToResponse(hold, sIds);
            }

            if ("EXPIRED".equals(reason) && hold.getExpiresAt().isAfter(Instant.now())) {
                // race guard: just got extended
                List<Long> sIds = holdRepository.findSeatIdsByHoldId(holdId);
                return mapToResponse(hold, sIds);
            }

            List<Long> seatIds = holdRepository.findSeatIdsByHoldId(holdId);
            
            if (hold.getStatus() == HoldStatus.CONSUMED && seatIds != null && !seatIds.isEmpty()) {
                List<Long> candidateBookingIds = bookingRepository.findBookingIdsBySeatIdsAndStatusIn(
                        seatIds, Arrays.asList(BookingStatus.PENDING, BookingStatus.FAILED));
                
                if (candidateBookingIds != null && !candidateBookingIds.isEmpty()) {
                    Collections.sort(candidateBookingIds); // ORDER BY id ASC to avoid deadlocks
                    for (Long bid : candidateBookingIds) {
                        Booking booking = bookingRepository.findByIdForUpdate(bid).orElse(null);
                        if (booking != null && (booking.getStatus() == BookingStatus.PENDING || booking.getStatus() == BookingStatus.FAILED)) {
                            booking.setStatus(BookingStatus.CANCELLED);
                            booking.setUpdatedAt(Instant.now());
                            bookingRepository.save(booking);
                        }
                    }
                }
            }

            // Lock seats second (after locking bookings, matching PaymentService lock order)
            List<ShowtimeSeat> seats = showtimeSeatRepository.findByHoldIdForUpdate(holdId);
            User actorUser = actorUserId != null ? userRepository.findById(actorUserId).orElse(null) : null;

            for (ShowtimeSeat seat : seats) {
                if (seat.getStatus() == ShowtimeSeatStatus.HELD) {
                    seat.setStatus(ShowtimeSeatStatus.AVAILABLE);
                    // Version is auto-incremented by Hibernate @Version
                    showtimeSeatRepository.save(seat);

                    SeatStatusHistory history = new SeatStatusHistory();
                    history.setShowtimeSeat(seat);
                    history.setFromStatus(ShowtimeSeatStatus.HELD);
                    history.setToStatus(ShowtimeSeatStatus.AVAILABLE);
                    history.setReason(reason);
                    history.setActorUser(actorUser);
                    history.setCreatedAt(Instant.now());
                    seatStatusHistoryRepository.save(history);
                }
            }

            if (hold.getStatus() == HoldStatus.ACTIVE || "EXPIRED".equals(reason)) {
                hold.setStatus(HoldStatus.EXPIRED);
            }
            if ("USER_RELEASED".equals(reason) && hold.getStatus() != HoldStatus.CONSUMED) {
                hold.setStatus(HoldStatus.RELEASED);
            }

            hold.setUpdatedAt(Instant.now());
            hold = holdRepository.save(hold);

            seatEventPublisher.publishSeatEvent(hold.getShowtime().getId(), seatIds, ShowtimeSeatStatus.AVAILABLE);

            return mapToResponse(hold, seatIds);
        });
    }

    private HoldResponse mapToResponse(Hold hold, List<Long> seatIds) {
        HoldResponse response = new HoldResponse();
        response.setId(hold.getId());
        response.setUserId(hold.getUser().getId());
        response.setShowtimeId(hold.getShowtime().getId());
        response.setIdempotencyKey(hold.getIdempotencyKey());
        response.setStatus(hold.getStatus().name());
        response.setExpiresAt(hold.getExpiresAt());
        response.setCreatedAt(hold.getCreatedAt());
        response.setUpdatedAt(hold.getUpdatedAt());
        response.setShowtimeSeatIds(seatIds);
        return response;
    }
}
