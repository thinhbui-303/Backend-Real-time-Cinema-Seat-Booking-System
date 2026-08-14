package com.cinema.hold.service;

import com.cinema.auth.repository.UserRepository;
import com.cinema.common.repository.SeatStatusHistoryRepository;
import com.cinema.exception.ForbiddenException;
import com.cinema.exception.ResourceNotFoundException;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "spring.task.scheduling.enabled=false")
public class HoldServiceReleaseTest {

    @Autowired
    private HoldService holdService;

    @Autowired
    private HoldRepository holdRepository;

    @Autowired
    private ShowtimeSeatRepository showtimeSeatRepository;
    
    @Autowired
    private SeatStatusHistoryRepository seatStatusHistoryRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long showtimeId;
    private Long userId1;
    private Long userId2;
    private List<Long> allSeatIds;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM hold_seats");
        jdbcTemplate.execute("DELETE FROM holds");
        jdbcTemplate.execute("DELETE FROM seat_status_history");
        
        List<Long> movieIds = jdbcTemplate.queryForList("SELECT id FROM movies WHERE title='Test Movie Release'", Long.class);
        if (!movieIds.isEmpty()) {
            Long mId = movieIds.get(0);
            List<Long> stIds = jdbcTemplate.queryForList("SELECT id FROM showtimes WHERE movie_id=" + mId, Long.class);
            for (Long stId : stIds) {
                jdbcTemplate.execute("DELETE FROM showtime_seats WHERE showtime_id=" + stId);
                jdbcTemplate.execute("DELETE FROM showtimes WHERE id=" + stId);
            }
            jdbcTemplate.execute("DELETE FROM movies WHERE id=" + mId);
        }
        
        List<Long> roomIds = jdbcTemplate.queryForList("SELECT id FROM rooms WHERE name='Room Release'", Long.class);
        if (!roomIds.isEmpty()) {
            Long rId = roomIds.get(0);
            jdbcTemplate.execute("DELETE FROM seats WHERE room_id=" + rId);
            jdbcTemplate.execute("DELETE FROM rooms WHERE id=" + rId);
        }
        
        jdbcTemplate.execute("DELETE FROM cinemas WHERE name='Test Cinema Release'");
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('release1@test.com', 'release2@test.com')");
        
        jdbcTemplate.execute("INSERT INTO roles (code, description) SELECT 'USER', 'User' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='USER')");
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'release1@test.com', 'User 1', 'hash', 'uuid1r', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='USER'");
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'release2@test.com', 'User 2', 'hash', 'uuid2r', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='USER'");
        
        jdbcTemplate.execute("INSERT INTO cinemas (name, address, description, status, created_at, updated_at) " +
                "VALUES ('Test Cinema Release', 'Address', 'Desc', 'ACTIVE', NOW(), NOW())");
        Long cinemaId = jdbcTemplate.queryForObject("SELECT id FROM cinemas WHERE name='Test Cinema Release' LIMIT 1", Long.class);

        jdbcTemplate.execute("INSERT INTO rooms (cinema_id, name, total_seats, status, created_at, updated_at) " +
                "VALUES (" + cinemaId + ", 'Room Release', 10, 'ACTIVE', NOW(), NOW())");
        Long roomId = jdbcTemplate.queryForObject("SELECT id FROM rooms WHERE name='Room Release' LIMIT 1", Long.class);
        
        for (int i = 1; i <= 10; i++) {
            jdbcTemplate.execute("INSERT INTO seats (room_id, seat_row, seat_number, seat_code, seat_type, is_active, created_at, updated_at) " +
                    "VALUES (" + roomId + ", 'Z', " + i + ", 'Z" + i + "', 'STANDARD', 1, NOW(), NOW())");
        }

        jdbcTemplate.execute("INSERT INTO movies (title, description, duration_minutes, release_date, genre, director, movie_cast, poster_url, status, created_at, updated_at) " +
                "VALUES ('Test Movie Release', 'Desc', 120, '2026-01-01', 'ACTION', 'Dir', 'Cast', 'Url', 'ACTIVE', NOW(), NOW())");
        Long movieId = jdbcTemplate.queryForObject("SELECT id FROM movies WHERE title='Test Movie Release' LIMIT 1", Long.class);

        jdbcTemplate.execute("INSERT INTO showtimes (movie_id, room_id, start_time, end_time, base_price, status, created_at, updated_at) " +
                "VALUES (" + movieId + ", " + roomId + ", '2026-10-10 10:00:00', '2026-10-10 12:00:00', 100.0, 'SCHEDULED', NOW(), NOW())");
        Long stId = jdbcTemplate.queryForObject("SELECT id FROM showtimes WHERE movie_id=" + movieId + " LIMIT 1", Long.class);

        // Create a dummy seat to misalign seats.id and showtime_seats.id
        jdbcTemplate.execute("INSERT INTO seats (room_id, seat_row, seat_number, seat_code, seat_type, is_active, created_at, updated_at) " +
                "VALUES (" + roomId + ", 'DUMMY', 99, 'DUMMY', 'STANDARD', 0, NOW(), NOW())");
        // We do NOT create a showtime_seat for the dummy seat, so showtime_seats.id will lag behind seats.id by 1!

        List<Long> seatIds = jdbcTemplate.queryForList("SELECT id FROM seats WHERE room_id=" + roomId + " AND seat_row != 'DUMMY'", Long.class);
        for (Long sId : seatIds) {
            jdbcTemplate.execute("INSERT INTO showtime_seats (showtime_id, seat_id, price, status, version) " +
                    "VALUES (" + stId + ", " + sId + ", 100.0, 'AVAILABLE', 0)");
        }

        userId1 = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email='release1@test.com'", Long.class);
        userId2 = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email='release2@test.com'", Long.class);
        
        showtimeId = stId;
        // CORRECT: Query showtime_seats.id instead of seat_id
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
    void testAutoReleaseExpiredHold() {
        Long seatId = allSeatIds.get(0);
        HoldResponse res = createTestHold(userId1, List.of(seatId));
        
        Hold hold = holdRepository.findById(res.getId()).orElseThrow();
        hold.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        holdRepository.save(hold);
        
        holdService.releaseExpiredHolds();
        
        Hold updatedHold = holdRepository.findById(hold.getId()).orElseThrow();
        assertEquals(HoldStatus.EXPIRED, updatedHold.getStatus());
        
        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, seatId).orElseThrow();
        assertEquals(ShowtimeSeatStatus.AVAILABLE, seat.getStatus());
        
        long historyCount = seatStatusHistoryRepository.count();
        assertTrue(historyCount > 0, "Seat status history must be created");
    }

    @Test
    void testManualReleaseSuccess() {
        Long seatId = allSeatIds.get(1);
        HoldResponse res = createTestHold(userId1, List.of(seatId));
        
        HoldResponse updated = holdService.releaseHold(userId1, res.getId());
        assertEquals("RELEASED", updated.getStatus());
        
        Hold hold = holdRepository.findById(res.getId()).orElseThrow();
        assertEquals(HoldStatus.RELEASED, hold.getStatus());
        
        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, seatId).orElseThrow();
        assertEquals(ShowtimeSeatStatus.AVAILABLE, seat.getStatus());
    }

    @Test
    void testManualReleaseForbidden() {
        Long seatId = allSeatIds.get(2);
        HoldResponse res = createTestHold(userId1, List.of(seatId));
        
        assertThrows(ForbiddenException.class, () -> holdService.releaseHold(userId2, res.getId()));
        
        Hold hold = holdRepository.findById(res.getId()).orElseThrow();
        assertEquals(HoldStatus.ACTIVE, hold.getStatus());
    }

    @Test
    void testReleaseNonExistentHold() {
        assertThrows(ResourceNotFoundException.class, () -> holdService.releaseHold(userId1, 99999L));
    }

    @Test
    void testReleaseIdempotent() {
        Long seatId = allSeatIds.get(3);
        HoldResponse res = createTestHold(userId1, List.of(seatId));
        
        HoldResponse updated1 = holdService.releaseHold(userId1, res.getId());
        assertEquals("RELEASED", updated1.getStatus());
        
        HoldResponse updated2 = holdService.releaseHold(userId1, res.getId());
        assertEquals("RELEASED", updated2.getStatus());
    }

    @Test
    void testRaceConditionJobAndManualRelease() throws InterruptedException {
        Long seatId = allSeatIds.get(4);
        HoldResponse res = createTestHold(userId1, List.of(seatId));
        
        Hold hold = holdRepository.findById(res.getId()).orElseThrow();
        hold.setExpiresAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        holdRepository.save(hold);
        
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);

        AtomicReference<Exception> err1 = new AtomicReference<>();
        AtomicReference<Exception> err2 = new AtomicReference<>();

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
                holdService.releaseHold(userId1, hold.getId());
            } catch (Exception e) {
                err2.set(e);
            } finally {
                done.countDown();
            }
        });

        latch.countDown();
        done.await();
        executor.shutdown();
        
        assertNull(err1.get(), "Job release should not fail");
        assertNull(err2.get(), "Manual release should not fail");
        
        Hold updatedHold = holdRepository.findById(hold.getId()).orElseThrow();
        assertTrue(updatedHold.getStatus() == HoldStatus.EXPIRED || updatedHold.getStatus() == HoldStatus.RELEASED, 
                "Hold must be either EXPIRED or RELEASED, got: " + updatedHold.getStatus());
                
        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, seatId).orElseThrow();
        assertEquals(ShowtimeSeatStatus.AVAILABLE, seat.getStatus());
    }
}
