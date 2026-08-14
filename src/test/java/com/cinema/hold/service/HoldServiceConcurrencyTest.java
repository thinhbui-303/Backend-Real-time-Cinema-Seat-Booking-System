package com.cinema.hold.service;

import com.cinema.auth.entity.User;
import com.cinema.auth.repository.UserRepository;
import com.cinema.exception.BadRequestException;
import com.cinema.exception.ResourceInUseException;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class HoldServiceConcurrencyTest {

    @Autowired
    private HoldService holdService;

    @Autowired
    private HoldRepository holdRepository;

    @Autowired
    private ShowtimeSeatRepository showtimeSeatRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long showtimeId;
    private Long userId1;
    private Long userId2;
    private List<Long> allSeatIds;

    @BeforeEach
    void setUp() {
        // Clean up previous run's holds
        jdbcTemplate.execute("DELETE FROM hold_seats");
        jdbcTemplate.execute("DELETE FROM holds");
        jdbcTemplate.execute("DELETE FROM seat_status_history");
        
        // Wipe all test data to start fresh safely (avoiding trigger/subquery conflicts)
        List<Long> movieIds = jdbcTemplate.queryForList("SELECT id FROM movies WHERE title='Test Movie 99'", Long.class);
        if (!movieIds.isEmpty()) {
            Long mId = movieIds.get(0);
            List<Long> stIds = jdbcTemplate.queryForList("SELECT id FROM showtimes WHERE movie_id=" + mId, Long.class);
            for (Long stId : stIds) {
                jdbcTemplate.execute("DELETE FROM showtime_seats WHERE showtime_id=" + stId);
                jdbcTemplate.execute("DELETE FROM showtimes WHERE id=" + stId);
            }
            jdbcTemplate.execute("DELETE FROM movies WHERE id=" + mId);
        }
        
        List<Long> roomIds = jdbcTemplate.queryForList("SELECT id FROM rooms WHERE name='Room 99'", Long.class);
        if (!roomIds.isEmpty()) {
            Long rId = roomIds.get(0);
            jdbcTemplate.execute("DELETE FROM seats WHERE room_id=" + rId);
            jdbcTemplate.execute("DELETE FROM rooms WHERE id=" + rId);
        }
        
        jdbcTemplate.execute("DELETE FROM cinemas WHERE name='Test Cinema 2'");
        jdbcTemplate.execute("DELETE FROM users WHERE email IN ('user1@test.com', 'user2@test.com')");
        
        // Recreate all test data
        jdbcTemplate.execute("INSERT INTO roles (code, description) SELECT 'USER', 'User' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE code='USER')");
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'user1@test.com', 'User 1', 'hash', 'uuid1', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='USER'");
        jdbcTemplate.execute("INSERT INTO users (email, full_name, password_hash, public_id, role_id, status, created_at, updated_at) " +
                "SELECT 'user2@test.com', 'User 2', 'hash', 'uuid2', id, 'ACTIVE', NOW(), NOW() FROM roles WHERE code='USER'");
        
        jdbcTemplate.execute("INSERT INTO cinemas (name, address, description, status, created_at, updated_at) " +
                "VALUES ('Test Cinema 2', 'Address', 'Desc', 'ACTIVE', NOW(), NOW())");
        Long cinemaId = jdbcTemplate.queryForObject("SELECT id FROM cinemas WHERE name='Test Cinema 2' LIMIT 1", Long.class);

        jdbcTemplate.execute("INSERT INTO rooms (cinema_id, name, total_seats, status, created_at, updated_at) " +
                "VALUES (" + cinemaId + ", 'Room 99', 10, 'ACTIVE', NOW(), NOW())");
        Long roomId = jdbcTemplate.queryForObject("SELECT id FROM rooms WHERE name='Room 99' LIMIT 1", Long.class);
        
        for (int i = 1; i <= 10; i++) {
            jdbcTemplate.execute("INSERT INTO seats (room_id, seat_row, seat_number, seat_code, seat_type, is_active, created_at, updated_at) " +
                    "VALUES (" + roomId + ", 'Z', " + i + ", 'Z" + i + "', 'STANDARD', 1, NOW(), NOW())");
        }

        jdbcTemplate.execute("INSERT INTO movies (title, description, duration_minutes, release_date, genre, director, movie_cast, poster_url, status, created_at, updated_at) " +
                "VALUES ('Test Movie 99', 'Desc', 120, '2026-01-01', 'ACTION', 'Dir', 'Cast', 'Url', 'ACTIVE', NOW(), NOW())");
        Long movieId = jdbcTemplate.queryForObject("SELECT id FROM movies WHERE title='Test Movie 99' LIMIT 1", Long.class);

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

        userId1 = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email='user1@test.com'", Long.class);
        userId2 = jdbcTemplate.queryForObject("SELECT id FROM users WHERE email='user2@test.com'", Long.class);
        
        showtimeId = stId;
        allSeatIds = jdbcTemplate.queryForList("SELECT id FROM showtime_seats WHERE showtime_id = " + showtimeId + " ORDER BY id ASC", Long.class);
    }

    @Test
    void testConcurrencySameSeat() throws InterruptedException {
        int threadCount = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);
        Long targetSeat = allSeatIds.get(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    latch.await();
                    HoldRequest req = new HoldRequest();
                    req.setShowtimeId(showtimeId);
                    req.setShowtimeSeatIds(List.of(targetSeat));
                    req.setIdempotencyKey(UUID.randomUUID().toString());
                    holdService.createHold(userId1, req);
                    successCount.incrementAndGet();
                } catch (ResourceInUseException | BadRequestException e) {
                    conflictCount.incrementAndGet();
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    done.countDown();
                }
            });
        }

        latch.countDown();
        done.await();

        assertEquals(1, successCount.get(), "Exactly one hold should succeed");
        assertEquals(19, conflictCount.get(), "19 holds should get conflict");
        
        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, targetSeat).orElseThrow();
        assertEquals(ShowtimeSeatStatus.HELD, seat.getStatus());
    }

    @Test
    void testDeadlockPrevention() throws InterruptedException {
        int iterations = 50;
        Long seat1 = allSeatIds.get(1);
        Long seat2 = allSeatIds.get(2);

        for (int i = 0; i < iterations; i++) {
            jdbcTemplate.execute("UPDATE showtime_seats SET status='AVAILABLE' WHERE id IN (" + seat1 + "," + seat2 + ") AND showtime_id=" + showtimeId);
            jdbcTemplate.execute("DELETE FROM hold_seats");
            jdbcTemplate.execute("DELETE FROM holds");
            
            ExecutorService executor = Executors.newFixedThreadPool(2);
            CountDownLatch latch = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(2);
            
            AtomicInteger successCount = new AtomicInteger(0);

            executor.submit(() -> {
                try {
                    latch.await();
                    HoldRequest req = new HoldRequest();
                    req.setShowtimeId(showtimeId);
                    req.setShowtimeSeatIds(Arrays.asList(seat1, seat2));
                    req.setIdempotencyKey(UUID.randomUUID().toString());
                    holdService.createHold(userId1, req);
                    successCount.incrementAndGet();
                } catch (ResourceInUseException ignored) {
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    done.countDown();
                }
            });

            executor.submit(() -> {
                try {
                    latch.await();
                    HoldRequest req = new HoldRequest();
                    req.setShowtimeId(showtimeId);
                    req.setShowtimeSeatIds(Arrays.asList(seat2, seat1));
                    req.setIdempotencyKey(UUID.randomUUID().toString());
                    holdService.createHold(userId2, req);
                    successCount.incrementAndGet();
                } catch (ResourceInUseException ignored) {
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    done.countDown();
                }
            });

            latch.countDown();
            done.await();
            executor.shutdown();

            assertEquals(1, successCount.get(), "Exactly 1 should succeed without deadlock");
        }
    }

    @Test
    void testIdempotencySequential() {
        Long seatId = allSeatIds.get(3);
        String idempotencyKey = UUID.randomUUID().toString();
        
        HoldRequest req1 = new HoldRequest();
        req1.setShowtimeId(showtimeId);
        req1.setShowtimeSeatIds(List.of(seatId));
        req1.setIdempotencyKey(idempotencyKey);

        HoldResponse res1 = holdService.createHold(userId1, req1);

        HoldRequest req2 = new HoldRequest();
        req2.setShowtimeId(showtimeId);
        req2.setShowtimeSeatIds(List.of(seatId));
        req2.setIdempotencyKey(idempotencyKey);

        HoldResponse res2 = holdService.createHold(userId1, req2);

        assertEquals(res1.getId(), res2.getId(), "Idempotent requests should return the same hold ID");
        assertEquals(1, holdRepository.count(), "Only 1 hold should be created in DB");
    }

    @Test
    void testAllOrNothing() {
        Long availableSeat = allSeatIds.get(4);
        Long heldSeat = allSeatIds.get(5);
        
        jdbcTemplate.execute("UPDATE showtime_seats SET status='HELD' WHERE id = " + heldSeat + " AND showtime_id=" + showtimeId);

        HoldRequest req = new HoldRequest();
        req.setShowtimeId(showtimeId);
        req.setShowtimeSeatIds(Arrays.asList(availableSeat, heldSeat));
        req.setIdempotencyKey(UUID.randomUUID().toString());

        assertThrows(ResourceInUseException.class, () -> holdService.createHold(userId1, req));

        ShowtimeSeat seat = showtimeSeatRepository.findByShowtimeIdAndId(showtimeId, availableSeat).orElseThrow();
        assertEquals(ShowtimeSeatStatus.AVAILABLE, seat.getStatus(), "Available seat should not be held if transaction rolls back");
    }

    @Test
    void testLimits() {
        HoldRequest req1 = new HoldRequest();
        req1.setShowtimeId(showtimeId);
        req1.setShowtimeSeatIds(Arrays.asList(allSeatIds.get(0), allSeatIds.get(1), allSeatIds.get(2), allSeatIds.get(3), 
                                              allSeatIds.get(4), allSeatIds.get(5), allSeatIds.get(6), allSeatIds.get(7), allSeatIds.get(8)));
        req1.setIdempotencyKey(UUID.randomUUID().toString());
        
        assertThrows(BadRequestException.class, () -> holdService.createHold(userId1, req1));

        HoldRequest req2 = new HoldRequest();
        req2.setShowtimeId(showtimeId);
        req2.setShowtimeSeatIds(List.of(allSeatIds.get(0)));
        req2.setIdempotencyKey(UUID.randomUUID().toString());
        holdService.createHold(userId2, req2);

        HoldRequest req3 = new HoldRequest();
        req3.setShowtimeId(showtimeId);
        req3.setShowtimeSeatIds(List.of(allSeatIds.get(1)));
        req3.setIdempotencyKey(UUID.randomUUID().toString());
        assertThrows(BadRequestException.class, () -> holdService.createHold(userId2, req3));
    }

    @Test
    void testConcurrentIdempotency() throws InterruptedException {
        Long seatId = allSeatIds.get(6);
        String idempotencyKey = UUID.randomUUID().toString();
        
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);

        AtomicReference<HoldResponse> res1 = new AtomicReference<>();
        AtomicReference<HoldResponse> res2 = new AtomicReference<>();
        AtomicReference<Exception> err1 = new AtomicReference<>();
        AtomicReference<Exception> err2 = new AtomicReference<>();

        Runnable task1 = () -> {
            try {
                latch.await();
                HoldRequest req = new HoldRequest();
                req.setShowtimeId(showtimeId);
                req.setShowtimeSeatIds(List.of(seatId));
                req.setIdempotencyKey(idempotencyKey);
                res1.set(holdService.createHold(userId1, req));
            } catch (Exception e) {
                err1.set(e);
            } finally {
                done.countDown();
            }
        };

        Runnable task2 = () -> {
            try {
                latch.await();
                HoldRequest req = new HoldRequest();
                req.setShowtimeId(showtimeId);
                req.setShowtimeSeatIds(List.of(seatId));
                req.setIdempotencyKey(idempotencyKey);
                res2.set(holdService.createHold(userId1, req));
            } catch (Exception e) {
                err2.set(e);
            } finally {
                done.countDown();
            }
        };

        executor.submit(task1);
        executor.submit(task2);

        latch.countDown();
        done.await();
        executor.shutdown();

        assertNull(err1.get(), "Thread 1 should not fail: " + err1.get());
        assertNull(err2.get(), "Thread 2 should not fail: " + err2.get());
        assertNotNull(res1.get(), "Response 1 should not be null");
        assertNotNull(res2.get(), "Response 2 should not be null");
        assertEquals(res1.get().getId(), res2.get().getId(), "Both threads should return the exact same Hold ID");
        assertEquals(1, holdRepository.count(), "Only 1 hold should be physically created in DB");
    }
}
