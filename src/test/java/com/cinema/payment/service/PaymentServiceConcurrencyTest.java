package com.cinema.payment.service;

import com.cinema.booking.entity.Booking;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.booking.dto.BookingResponse;
import com.cinema.booking.service.BookingService;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.hold.service.HoldService;
import com.cinema.payment.repository.PaymentRepository;
import com.cinema.payment.enums.PaymentStatus;
import com.cinema.payment.dto.PaymentResponse;
import com.cinema.payment.gateway.GatewayStatus;
import com.cinema.payment.gateway.PaymentGateway;
import com.cinema.payment.gateway.PaymentGatewayResult;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
@Testcontainers
public class PaymentServiceConcurrencyTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private HoldService holdService;

    @Autowired
    private HoldRepository holdRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ShowtimeSeatRepository showtimeSeatRepository;

    @SpyBean
    private PaymentGateway paymentGateway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long showtimeId;
    private Long customerUserId;
    private List<Long> allSeatIds;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM payments");
        jdbcTemplate.execute("DELETE FROM booking_seats");
        jdbcTemplate.execute("DELETE FROM bookings");
        jdbcTemplate.execute("DELETE FROM hold_seats");
        jdbcTemplate.execute("DELETE FROM holds");
        jdbcTemplate.execute("DELETE FROM seat_status_history");
        
        List<Long> movieIds = jdbcTemplate.queryForList("SELECT id FROM movies WHERE title='Test Movie Booking'", Long.class);
        if (!movieIds.isEmpty()) {
            Long mId = movieIds.get(0);
            List<Long> stIds = jdbcTemplate.queryForList("SELECT id FROM showtimes WHERE movie_id=" + mId, Long.class);
            for (Long stId : stIds) {
                jdbcTemplate.execute("DELETE FROM showtime_seats WHERE showtime_id=" + stId);
                jdbcTemplate.execute("DELETE FROM showtimes WHERE id=" + stId);
            }
            jdbcTemplate.execute("DELETE FROM movies WHERE id=" + mId);
        }
        
        List<Long> roomIds = jdbcTemplate.queryForList("SELECT id FROM rooms WHERE name='Room Booking'", Long.class);
        if (!roomIds.isEmpty()) {
            Long rId = roomIds.get(0);
            jdbcTemplate.execute("DELETE FROM seats WHERE room_id=" + rId);
            jdbcTemplate.execute("DELETE FROM rooms WHERE id=" + rId);
        }
        
        jdbcTemplate.execute("DELETE FROM cinemas WHERE name='Test Cinema Booking'");
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('customer@test.com')");
        
        jdbcTemplate.execute("INSERT INTO roles (code, description) SELECT 'USER', 'User' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='USER')");
        
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'customer@test.com', 'Customer', 'hash', 'uuid1b', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='USER'");
        
        jdbcTemplate.execute("INSERT INTO cinemas (name, address, description, status, created_at, updated_at) " +
                "VALUES ('Test Cinema Booking', 'Address', 'Desc', 'ACTIVE', NOW(), NOW())");
        Long cinemaId = jdbcTemplate.queryForObject("SELECT id FROM cinemas WHERE name='Test Cinema Booking' LIMIT 1", Long.class);

        jdbcTemplate.execute("INSERT INTO rooms (cinema_id, name, total_seats, status, created_at, updated_at) " +
                "VALUES (" + cinemaId + ", 'Room Booking', 20, 'ACTIVE', NOW(), NOW())");
        Long roomId = jdbcTemplate.queryForObject("SELECT id FROM rooms WHERE name='Room Booking' LIMIT 1", Long.class);
        
        for (int i = 1; i <= 20; i++) {
            jdbcTemplate.execute("INSERT INTO seats (room_id, seat_row, seat_number, seat_code, seat_type, is_active, created_at, updated_at) " +
                    "VALUES (" + roomId + ", 'Z', " + i + ", 'Z" + i + "', 'STANDARD', 1, NOW(), NOW())");
        }

        jdbcTemplate.execute("INSERT INTO movies (title, description, duration_minutes, release_date, genre, director, movie_cast, poster_url, status, created_at, updated_at) " +
                "VALUES ('Test Movie Booking', 'Desc', 120, '2026-01-01', 'ACTION', 'Dir', 'Cast', 'Url', 'ACTIVE', NOW(), NOW())");
        Long movieId = jdbcTemplate.queryForObject("SELECT id FROM movies WHERE title='Test Movie Booking' LIMIT 1", Long.class);

        jdbcTemplate.execute("INSERT INTO showtimes (movie_id, room_id, start_time, end_time, base_price, status, created_at, updated_at) " +
                "VALUES (" + movieId + ", " + roomId + ", '2026-10-10 10:00:00', '2026-10-10 12:00:00', 100.0, 'SCHEDULED', NOW(), NOW())");
        Long stId = jdbcTemplate.queryForObject("SELECT id FROM showtimes WHERE movie_id=" + movieId + " LIMIT 1", Long.class);

        // Create a dummy seat to misalign seats.id and showtime_seats.id
        jdbcTemplate.execute("INSERT INTO seats (room_id, seat_row, seat_number, seat_code, seat_type, is_active, created_at, updated_at) " +
                "VALUES (" + roomId + ", 'DUMMY', 99, 'DUMMY', 'STANDARD', 0, NOW(), NOW())");

        List<Long> seatIds = jdbcTemplate.queryForList("SELECT id FROM seats WHERE room_id=" + roomId + " AND seat_row != 'DUMMY'", Long.class);
        for (Long sId : seatIds) {
            jdbcTemplate.execute("INSERT INTO showtime_seats (showtime_id, seat_id, price, status, version) " +
                    "VALUES (" + stId + ", " + sId + ", 100.0, 'AVAILABLE', 0)");
        }

        customerUserId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email='customer@test.com'", Long.class);
        showtimeId = stId;
        allSeatIds = jdbcTemplate.queryForList("SELECT id FROM showtime_seats WHERE showtime_id = " + showtimeId + " ORDER BY id ASC", Long.class);
        
        Mockito.reset(paymentGateway);
    }

    private Long createPendingBooking() {
        Long seatId = allSeatIds.remove(0);
        
        HoldRequest hReq = new HoldRequest();
        hReq.setShowtimeId(showtimeId);
        hReq.setShowtimeSeatIds(List.of(seatId));
        hReq.setIdempotencyKey(UUID.randomUUID().toString());
        HoldResponse holdRes = holdService.createHold(customerUserId, hReq);

        BookingResponse bRes = bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), UUID.randomUUID().toString());
        return bRes.getId();
    }

    @Test
    void test1_SuccessAtomicConsistency() {
        Long bookingId = createPendingBooking();
        String idempotencyKey = UUID.randomUUID().toString();

        PaymentResponse res = paymentService.processPayment(bookingId, idempotencyKey, "CREDIT_CARD");

        assertEquals("SUCCESS", res.getStatus());
        assertNotNull(res.getGatewayTransactionId());

        // Single JDBC query to verify atomic state
        Long count = jdbcTemplate.queryForObject(
            "SELECT count(*) FROM bookings b " +
            "JOIN booking_seats bs ON bs.booking_id = b.id " +
            "JOIN showtime_seats ss ON ss.id = bs.showtime_seat_id " +
            "WHERE b.id = ? AND b.status = 'PAID' AND ss.status = 'BOOKED'",
            Long.class, bookingId);
            
        assertEquals(1, count, "Atomic consistency check failed for PAID booking and BOOKED seat");
    }

    @Test
    void test2_FailureLeavesSeatHeld() {
        Long bookingId = createPendingBooking();
        String idempotencyKey = UUID.randomUUID().toString();

        PaymentResponse res = paymentService.processPayment(bookingId, idempotencyKey, "SIMULATE_FAIL");

        assertEquals("FAILED", res.getStatus());

        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(BookingStatus.FAILED, booking.getStatus());

        String status = jdbcTemplate.queryForObject(
            "SELECT ss.status FROM booking_seats bs JOIN showtime_seats ss ON ss.id = bs.showtime_seat_id WHERE bs.booking_id = ?",
            String.class, bookingId);
        assertEquals("HELD", status, "Seat must remain HELD after failed payment");
    }

    @Test
    void test3_TimeoutPayment() {
        Long bookingId = createPendingBooking();
        String idempotencyKey = UUID.randomUUID().toString();

        PaymentResponse res = paymentService.processPayment(bookingId, idempotencyKey, "SIMULATE_TIMEOUT");

        assertEquals("TIMEOUT", res.getStatus());

        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(BookingStatus.FAILED, booking.getStatus());
        
        String status = jdbcTemplate.queryForObject(
            "SELECT ss.status FROM booking_seats bs JOIN showtime_seats ss ON ss.id = bs.showtime_seat_id WHERE bs.booking_id = ?",
            String.class, bookingId);
        assertEquals("HELD", status);
    }

    @Test
    void test4_IdempotencySameKey() {
        Long bookingId = createPendingBooking();
        String idempotencyKey = UUID.randomUUID().toString();

        PaymentResponse res1 = paymentService.processPayment(bookingId, idempotencyKey, "CREDIT_CARD");
        assertEquals("SUCCESS", res1.getStatus());

        PaymentResponse res2 = paymentService.processPayment(bookingId, idempotencyKey, "CREDIT_CARD");
        assertEquals("SUCCESS", res2.getStatus());
        assertEquals(res1.getId(), res2.getId());

        verify(paymentGateway, times(1)).charge(any(), eq("CREDIT_CARD"));
    }

    @Test
    void test5_RetryNewKeyAfterFailure() {
        Long bookingId = createPendingBooking();
        String key1 = UUID.randomUUID().toString();

        // 1. Fail
        PaymentResponse res1 = paymentService.processPayment(bookingId, key1, "SIMULATE_FAIL");
        assertEquals("FAILED", res1.getStatus());

        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(BookingStatus.FAILED, booking.getStatus());

        // 2. Retry success
        String key2 = UUID.randomUUID().toString();
        PaymentResponse res2 = paymentService.processPayment(bookingId, key2, "CREDIT_CARD");
        assertEquals("SUCCESS", res2.getStatus());
        
        booking = bookingRepository.findById(bookingId).orElseThrow();
        assertEquals(BookingStatus.PAID, booking.getStatus());
        
        String status = jdbcTemplate.queryForObject(
            "SELECT ss.status FROM booking_seats bs JOIN showtime_seats ss ON ss.id = bs.showtime_seat_id WHERE bs.booking_id = ?",
            String.class, bookingId);
        assertEquals("BOOKED", status);
        
        verify(paymentGateway, times(1)).charge(any(), eq("SIMULATE_FAIL"));
        verify(paymentGateway, times(1)).charge(any(), eq("CREDIT_CARD"));
    }

    @Test
    void test6_RaceCondition_JobReleaseConsumedHold_vs_PaymentRetry() throws InterruptedException {
        Long bookingId = createPendingBooking();
        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        
        // 1. Initial Failure
        String key1 = UUID.randomUUID().toString();
        paymentService.processPayment(bookingId, key1, "SIMULATE_FAIL");
        
        // Setup Hold to be expired (Job looks for CONSUMED holds that are expired)
        Long holdId = jdbcTemplate.queryForObject(
            "SELECT hs.hold_id FROM booking_seats bs " +
            "JOIN hold_seats hs ON hs.showtime_seat_id = bs.showtime_seat_id " +
            "WHERE bs.booking_id = ?", Long.class, bookingId);
            
        jdbcTemplate.update("UPDATE holds SET expires_at = ? WHERE id = ?", 
            Instant.now().minus(5, ChronoUnit.MINUTES), holdId);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);

        AtomicReference<Exception> err1 = new AtomicReference<>();
        AtomicReference<Exception> err2 = new AtomicReference<>();
        
        // Thread 1: Job Release
        executor.submit(() -> {
            try {
                latch.await();
                holdService.releaseExpiredHolds();
            } catch (Exception e) {
                err1.set(e);
            } finally {
                done.countDown();
            }
        });

        // Thread 2: Payment Retry
        executor.submit(() -> {
            try {
                latch.await();
                String key2 = UUID.randomUUID().toString();
                paymentService.processPayment(bookingId, key2, "CREDIT_CARD");
            } catch (Exception e) {
                err2.set(e);
            } finally {
                done.countDown();
            }
        });

        latch.countDown();
        done.await();
        executor.shutdown();

        // Neither thread should throw any unhandled exception (Deadlock or 500)
        // If Payment wins: Job finds booking PAID and does not cancel
        // If Job wins: Payment finds booking CANCELLED and fails with 409 ConflictException 
        
        // If err2 is not null, it must be ConflictException
        if (err2.get() != null) {
            assertTrue(err2.get().getMessage().contains("PENDING or FAILED state") || 
                       err2.get().getMessage().contains("no longer HELD"), 
                       "Unexpected error from payment thread: " + err2.get().getMessage());
        }
        
        assertNull(err1.get(), "Job thread threw an exception");

        Booking finalBooking = bookingRepository.findById(bookingId).orElseThrow();
        
        String finalSeatStatus = jdbcTemplate.queryForObject(
            "SELECT ss.status FROM booking_seats bs JOIN showtime_seats ss ON ss.id = bs.showtime_seat_id WHERE bs.booking_id = ?",
            String.class, bookingId);

        assertTrue(finalBooking.getStatus() == BookingStatus.PAID || finalBooking.getStatus() == BookingStatus.CANCELLED,
            "Booking must be PAID or CANCELLED, got: " + finalBooking.getStatus());
            
        if (finalBooking.getStatus() == BookingStatus.PAID) {
            assertEquals("BOOKED", finalSeatStatus);
        } else {
            assertEquals("AVAILABLE", finalSeatStatus);
        }
    }
}
