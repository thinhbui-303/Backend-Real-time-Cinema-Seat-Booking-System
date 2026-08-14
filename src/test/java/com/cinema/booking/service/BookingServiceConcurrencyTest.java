package com.cinema.booking.service;

import com.cinema.auth.repository.UserRepository;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.booking.dto.BookingHoldRequest;
import com.cinema.booking.dto.BookingResponse;
import com.cinema.booking.dto.BookingStaffRequest;
import com.cinema.exception.ConflictException;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.hold.service.HoldService;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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

@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
@Testcontainers
public class BookingServiceConcurrencyTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private HoldService holdService;

    @Autowired
    private HoldRepository holdRepository;

    @Autowired
    private ShowtimeSeatRepository showtimeSeatRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long showtimeId;
    private Long customerUserId;
    private Long staffUserId;
    private List<Long> allSeatIds;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM booking_seats");
        jdbcTemplate.execute("DELETE FROM payments");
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
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('customer@test.com', 'staff@test.com')");
        
        jdbcTemplate.execute("INSERT INTO roles (code, description) SELECT 'USER', 'User' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='USER')");
        jdbcTemplate.execute("INSERT INTO roles (code, description) SELECT 'STAFF', 'Staff' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='STAFF')");
        
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'customer@test.com', 'Customer', 'hash', 'uuid1b', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='USER'");
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'staff@test.com', 'Staff', 'hash', 'uuid2b', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='STAFF'");
        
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
        staffUserId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email='staff@test.com'", Long.class);
        
        showtimeId = stId;
        allSeatIds = jdbcTemplate.queryForList("SELECT id FROM showtime_seats WHERE showtime_id = " + showtimeId + " ORDER BY id ASC", Long.class);
    }

    private HoldResponse createTestHold(Long userId, List<Long> seats) {
        HoldRequest req = new HoldRequest();
        req.setShowtimeId(showtimeId);
        req.setShowtimeSeatIds(seats);
        req.setIdempotencyKey(UUID.randomUUID().toString());
        return holdService.createHold(userId, req);
    }

    @Test
    void test1_CustomerBookingFromValidHold() {
        Long seatId = allSeatIds.get(0);
        HoldResponse holdRes = createTestHold(customerUserId, List.of(seatId));

        String idempotencyKey = UUID.randomUUID().toString();
        BookingResponse bookingRes = bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), idempotencyKey);

        assertEquals("PENDING", bookingRes.getStatus());
        assertEquals(customerUserId, bookingRes.getUserId());
        assertEquals(customerUserId, bookingRes.getCreatedByUserId());

        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, seatId).orElseThrow();
        assertEquals(ShowtimeSeatStatus.HELD, seat.getStatus(), "Seat should still be HELD, not BOOKED yet");

        Hold hold = holdRepository.findById(holdRes.getId()).orElseThrow();
        assertEquals(HoldStatus.CONSUMED, hold.getStatus());
    }

    @Test
    void test2_CustomerBookingFromExpiredHold() {
        Long seatId = allSeatIds.get(1);
        HoldResponse holdRes = createTestHold(customerUserId, List.of(seatId));

        Hold hold = holdRepository.findById(holdRes.getId()).orElseThrow();
        hold.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        holdRepository.save(hold);

        String idempotencyKey = UUID.randomUUID().toString();
        
        assertThrows(ConflictException.class, () -> 
                bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), idempotencyKey));
                
        // Seats are still HELD (job hasn't run), but booking is refused
        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, seatId).orElseThrow();
        assertEquals(ShowtimeSeatStatus.HELD, seat.getStatus());
    }

    @Test
    void test3_CustomerIdempotency() {
        Long seatId = allSeatIds.get(2);
        HoldResponse holdRes = createTestHold(customerUserId, List.of(seatId));

        String idempotencyKey = UUID.randomUUID().toString();
        BookingResponse res1 = bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), idempotencyKey);
        BookingResponse res2 = bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), idempotencyKey);

        assertEquals(res1.getId(), res2.getId());
        assertEquals(1, bookingRepository.count(), "Only 1 booking should be physically created in DB");
    }

    @Test
    void test4_RaceCondition_JobRelease_vs_Booking() throws InterruptedException {
        Long seatId = allSeatIds.get(3);
        HoldResponse holdRes = createTestHold(customerUserId, List.of(seatId));

        Hold hold = holdRepository.findById(holdRes.getId()).orElseThrow();
        hold.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        holdRepository.save(hold);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);

        AtomicReference<Exception> err1 = new AtomicReference<>();
        AtomicReference<Exception> err2 = new AtomicReference<>();
        AtomicReference<BookingResponse> bookingRes = new AtomicReference<>();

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

        executor.submit(() -> {
            try {
                latch.await();
                String key = UUID.randomUUID().toString();
                bookingRes.set(bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), key));
            } catch (Exception e) {
                err2.set(e);
            } finally {
                done.countDown();
            }
        });

        latch.countDown();
        done.await();
        executor.shutdown();

        // One of them must fail (or at least conceptually one wins).
        // Actually, if job wins, hold is EXPIRED -> Booking fails with Conflict (or NotFound if not active)
        // If Booking wins, hold is CONSUMED -> Job sees expiresAt but status is CONSUMED (not ACTIVE) -> does nothing.
        // But since we manually set expiresAt to PAST, if Booking wins it throws ConflictException explicitly checking expiresAt!
        // So Booking ALWAYS fails if expiresAt <= NOW(), regardless of race!
        
        assertNotNull(err2.get());
        assertTrue(err2.get() instanceof ConflictException);
        
        Hold updatedHold = holdRepository.findById(holdRes.getId()).orElseThrow();
        assertTrue(updatedHold.getStatus() == HoldStatus.EXPIRED || updatedHold.getStatus() == HoldStatus.ACTIVE, 
                   "Hold should be expired by job, or still active if job failed");
    }

    @Test
    void test5_StaffCreatesBookingDirectly() {
        Long seatId = allSeatIds.get(4);
        
        BookingStaffRequest req = new BookingStaffRequest();
        req.setCustomerUserId(customerUserId);
        req.setShowtimeId(showtimeId);
        req.setShowtimeSeatIds(List.of(seatId));
        req.setIdempotencyKey(UUID.randomUUID().toString());
        
        BookingResponse res = bookingService.createBookingByStaff(staffUserId, req);
        
        assertNotNull(res);
        assertEquals("PENDING", res.getStatus());
        assertEquals(customerUserId, res.getUserId());
        assertEquals(staffUserId, res.getCreatedByUserId());
        
        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, seatId).orElseThrow();
        assertEquals(ShowtimeSeatStatus.HELD, seat.getStatus());
    }

    @Test
    void test6_RaceCondition_StaffBook_vs_CustomerHold() throws InterruptedException {
        Long seatId = allSeatIds.get(5);
        
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);

        AtomicReference<Exception> err1 = new AtomicReference<>();
        AtomicReference<Exception> err2 = new AtomicReference<>();

        executor.submit(() -> {
            try {
                latch.await();
                BookingStaffRequest req = new BookingStaffRequest();
                req.setCustomerUserId(customerUserId);
                req.setShowtimeId(showtimeId);
                req.setShowtimeSeatIds(List.of(seatId));
                req.setIdempotencyKey(UUID.randomUUID().toString());
                bookingService.createBookingByStaff(staffUserId, req);
            } catch (Exception e) {
                err1.set(e);
            } finally {
                done.countDown();
            }
        });

        executor.submit(() -> {
            try {
                latch.await();
                createTestHold(customerUserId, List.of(seatId));
            } catch (Exception e) {
                err2.set(e);
            } finally {
                done.countDown();
            }
        });

        latch.countDown();
        done.await();
        executor.shutdown();

        boolean oneFailed = (err1.get() != null && err2.get() == null) || (err1.get() == null && err2.get() != null);
        assertTrue(oneFailed, "Exactly one thread should fail due to lock/conflict");
    }

    @Test
    void test7_StaffIdempotency() {
        Long seatId = allSeatIds.get(6);
        
        BookingStaffRequest req = new BookingStaffRequest();
        req.setCustomerUserId(customerUserId);
        req.setShowtimeId(showtimeId);
        req.setShowtimeSeatIds(List.of(seatId));
        req.setIdempotencyKey(UUID.randomUUID().toString());
        
        long initialHoldCount = holdRepository.count();
        
        BookingResponse res1 = bookingService.createBookingByStaff(staffUserId, req);
        BookingResponse res2 = bookingService.createBookingByStaff(staffUserId, req);
        
        assertEquals(res1.getId(), res2.getId());
        
        long finalHoldCount = holdRepository.count();
        assertEquals(initialHoldCount + 1, finalHoldCount, "Only ONE implicit hold should have been created");
    }

    @Test
    void test8_CreatedByValidationViaJdbc() {
        Long seatIdCust = allSeatIds.get(7);
        HoldResponse holdRes = createTestHold(customerUserId, List.of(seatIdCust));
        BookingResponse custBooking = bookingService.createBookingFromHold(customerUserId, customerUserId, holdRes.getId(), UUID.randomUUID().toString());
        
        Long seatIdStaff = allSeatIds.get(8);
        BookingStaffRequest req = new BookingStaffRequest();
        req.setCustomerUserId(customerUserId);
        req.setShowtimeId(showtimeId);
        req.setShowtimeSeatIds(List.of(seatIdStaff));
        req.setIdempotencyKey(UUID.randomUUID().toString());
        BookingResponse staffBooking = bookingService.createBookingByStaff(staffUserId, req);
        
        Map<String, Object> dbCustBooking = jdbcTemplate.queryForMap("SELECT created_by_user_id FROM bookings WHERE id = ?", custBooking.getId());
        assertEquals(customerUserId, Long.valueOf(dbCustBooking.get("created_by_user_id").toString()));
        
        Map<String, Object> dbStaffBooking = jdbcTemplate.queryForMap("SELECT created_by_user_id FROM bookings WHERE id = ?", staffBooking.getId());
        assertEquals(staffUserId, Long.valueOf(dbStaffBooking.get("created_by_user_id").toString()));
    }
}
