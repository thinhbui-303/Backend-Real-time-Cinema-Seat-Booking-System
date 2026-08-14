package com.cinema.booking.service;

import com.cinema.auth.entity.Role;
import com.cinema.auth.entity.User;

import com.cinema.auth.enums.UserStatus;
import com.cinema.auth.repository.RoleRepository;
import com.cinema.auth.repository.UserRepository;
import com.cinema.booking.dto.BookingDetailResponse;
import com.cinema.booking.dto.BookingHistoryResponse;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.entity.BookingSeat;
import com.cinema.booking.entity.BookingSeatId;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.booking.repository.BookingSeatRepository;
import com.cinema.cancellation.repository.BookingCancellationRepository;
import com.cinema.catalog.entity.Cinema;
import com.cinema.catalog.entity.Movie;
import com.cinema.catalog.entity.Room;
import com.cinema.catalog.enums.RoomStatus;
import com.cinema.catalog.entity.Seat;
import com.cinema.catalog.enums.CinemaStatus;
import com.cinema.catalog.enums.MovieStatus;
import com.cinema.catalog.enums.SeatType;
import com.cinema.catalog.repository.CinemaRepository;
import com.cinema.catalog.repository.MovieRepository;
import com.cinema.catalog.repository.RoomRepository;
import com.cinema.catalog.repository.SeatRepository;
import com.cinema.common.repository.SeatStatusHistoryRepository;
import com.cinema.exception.ConflictException;
import com.cinema.exception.ForbiddenException;
import com.cinema.payment.entity.Payment;

import com.cinema.payment.enums.PaymentStatus;
import com.cinema.payment.repository.PaymentRepository;
import com.cinema.payment.service.PaymentService;
import com.cinema.showtime.entity.Showtime;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import com.cinema.showtime.enums.ShowtimeStatus;
import com.cinema.showtime.repository.ShowtimeRepository;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.context.ApplicationContext;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest

class BookingCancelAndHistoryTest {

    @Autowired private BookingService bookingService;
    @Autowired private PaymentService paymentService;
    @Autowired private BookingRepository bookingRepo;
    @Autowired private BookingSeatRepository bookingSeatRepo;
    @Autowired private ShowtimeSeatRepository showtimeSeatRepo;
    @Autowired private ShowtimeRepository showtimeRepo;
    @Autowired private MovieRepository movieRepo;
    @Autowired private CinemaRepository cinemaRepo;
    @Autowired private RoomRepository roomRepo;
    @Autowired private SeatRepository seatRepo;
    @Autowired private UserRepository userRepo;
    @Autowired private RoleRepository roleRepo;
    @Autowired private PaymentRepository paymentRepo;
    @Autowired private BookingCancellationRepository cancellationRepo;
    @Autowired private SeatStatusHistoryRepository historyRepo;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ApplicationContext applicationContext;

    private User user1;
    private User user2;
    private Showtime showtime;
    private ShowtimeSeat seat1;
    private ShowtimeSeat seat2;

    @BeforeEach
    void setUp() {
        org.springframework.jdbc.core.JdbcTemplate jdbc = applicationContext.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        jdbc.execute("DELETE FROM hold_seats");
        jdbc.execute("DELETE FROM holds");
        historyRepo.deleteAll();
        cancellationRepo.deleteAll();
        paymentRepo.deleteAll();
        bookingSeatRepo.deleteAll();
        bookingRepo.deleteAll();
        showtimeSeatRepo.deleteAll();
        showtimeRepo.deleteAll();
        seatRepo.deleteAll();
        roomRepo.deleteAll();
        cinemaRepo.deleteAll();
        movieRepo.deleteAll();
        userRepo.deleteAll();
        roleRepo.deleteAll();

        Role role = new Role();
        role.setCode("CUSTOMER");
        roleRepo.save(role);

        user1 = new User();
        user1.setPublicId(UUID.randomUUID().toString());
        user1.setEmail("user1@example.com");
        user1.setPasswordHash("hash");
        user1.setFullName("User 1");
        user1.setRole(role);
        user1.setCreatedAt(Instant.now());
        user1.setUpdatedAt(Instant.now());
        user1.setStatus(UserStatus.ACTIVE);
        userRepo.save(user1);

        user2 = new User();
        user2.setPublicId(UUID.randomUUID().toString());
        user2.setEmail("user2@example.com");
        user2.setPasswordHash("hash");
        user2.setFullName("User 2");
        user2.setRole(role);
        user2.setCreatedAt(Instant.now());
        user2.setUpdatedAt(Instant.now());
        user2.setStatus(UserStatus.ACTIVE);
        userRepo.save(user2);

        Movie movie = new Movie();
        movie.setTitle("Test Movie");
        movie.setDescription("Desc");
        movie.setDurationMinutes((short)120);
        movie.setStatus(MovieStatus.ACTIVE);
        movie.setCreatedAt(Instant.now());
        movie.setUpdatedAt(Instant.now());
        movie.setStatus(MovieStatus.ACTIVE); movie.setCreatedAt(Instant.now()); movie.setUpdatedAt(Instant.now()); movieRepo.save(movie);

        Cinema cinema = new Cinema();
        cinema.setName("Test Cinema");
        cinema.setAddress("Test Loc");
        cinema.setStatus(CinemaStatus.ACTIVE);
        cinema.setCreatedAt(Instant.now());
        cinema.setUpdatedAt(Instant.now());
        cinema.setStatus(CinemaStatus.ACTIVE); cinema.setCreatedAt(Instant.now()); cinema.setUpdatedAt(Instant.now()); cinemaRepo.save(cinema);

        Room room = new Room();
        room.setCinema(cinema);
        room.setName("Room 1");
        room.setStatus(RoomStatus.ACTIVE); room.setCreatedAt(Instant.now()); room.setUpdatedAt(Instant.now()); roomRepo.save(room);

        Seat s1 = new Seat();
        s1.setRoom(room);
        s1.setSeatRow("A");
        s1.setSeatNumber((short) 1);
        s1.setSeatCode("A1");
        s1.setSeatType(SeatType.STANDARD); s1.setIsActive(true); s1.setCreatedAt(Instant.now()); s1.setUpdatedAt(Instant.now());
        s1.setIsActive(true);
        seatRepo.save(s1);

        Seat s2 = new Seat();
        s2.setRoom(room);
        s2.setSeatRow("A");
        s2.setSeatNumber((short) 2);
        s2.setSeatCode("A2");
        s2.setSeatType(SeatType.STANDARD); s2.setIsActive(true); s2.setCreatedAt(Instant.now()); s2.setUpdatedAt(Instant.now());
        s2.setIsActive(true);
        seatRepo.save(s2);

        showtime = new Showtime();
        showtime.setMovie(movie);
        showtime.setRoom(room);
        showtime.setStartTime(LocalDateTime.now().plusDays(1));
        showtime.setEndTime(showtime.getStartTime().plusMinutes(120));
        showtime.setBasePrice(new BigDecimal("100000"));
        showtime.setStatus(ShowtimeStatus.SCHEDULED);
        showtime.setCreatedAt(Instant.now());
        showtime.setUpdatedAt(Instant.now());
        showtime.setStatus(ShowtimeStatus.SCHEDULED); showtime.setCreatedAt(Instant.now()); showtime.setUpdatedAt(Instant.now()); showtimeRepo.save(showtime);

        seat1 = new ShowtimeSeat();
        seat1.setShowtime(showtime);
        seat1.setSeat(s1);
        seat1.setPrice(new BigDecimal("100000"));
        seat1.setStatus(ShowtimeSeatStatus.AVAILABLE);
        seat1.setVersion(0);
        showtimeSeatRepo.save(seat1);

        seat2 = new ShowtimeSeat();
        seat2.setShowtime(showtime);
        seat2.setSeat(s2);
        seat2.setPrice(new BigDecimal("100000"));
        seat2.setStatus(ShowtimeSeatStatus.AVAILABLE);
        seat2.setVersion(0);
        showtimeSeatRepo.save(seat2);
    }

    private Booking createTestBooking(User user, BookingStatus status) {
        return transactionTemplate.execute(s -> {
            Booking b = new Booking();
            b.setPublicId(UUID.randomUUID().toString());
            b.setUser(user);
            b.setCreatedByUser(user);
            b.setShowtime(showtime);
            b.setTotalAmount(new BigDecimal("100000"));
            b.setStatus(status);
            b.setIdempotencyKey(UUID.randomUUID().toString());
            b.setCreatedAt(Instant.now());
            b.setUpdatedAt(Instant.now());
            bookingRepo.save(b);

            BookingSeat bs = new BookingSeat();
            bs.setId(new BookingSeatId(b.getId(), seat1.getId()));
            bs.setBooking(b);
            bs.setShowtimeSeat(showtimeSeatRepo.findById(seat1.getId()).orElseThrow());
            bs.setPriceAtBooking(new BigDecimal("100000"));
            bookingSeatRepo.save(bs);

            ShowtimeSeat ss = showtimeSeatRepo.findById(seat1.getId()).orElseThrow(); ss.setStatus(ShowtimeSeatStatus.HELD); showtimeSeatRepo.save(ss);

            return b;
        });
    }

    @Test
    void testCancelPendingBooking() {
        Booking b = createTestBooking(user1, BookingStatus.PENDING);
        bookingService.cancelBooking(b.getId(), user1.getId());

        Booking after = bookingRepo.findById(b.getId()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, after.getStatus());
        
        ShowtimeSeat ss = showtimeSeatRepo.findById(seat1.getId()).orElseThrow();
        assertEquals(ShowtimeSeatStatus.AVAILABLE, ss.getStatus());
        
        assertEquals(1, cancellationRepo.count());
    }

    @Test
    void testCancelFailedBooking() {
        Booking b = createTestBooking(user1, BookingStatus.FAILED);
        bookingService.cancelBooking(b.getId(), user1.getId());

        Booking after = bookingRepo.findById(b.getId()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, after.getStatus());
    }

    @Test
    void testCancelPaidBooking_ThrowsConflict() {
        Booking b = createTestBooking(user1, BookingStatus.PAID);
        assertThrows(ConflictException.class, () -> bookingService.cancelBooking(b.getId(), user1.getId()));
        
        Booking after = bookingRepo.findById(b.getId()).orElseThrow();
        assertEquals(BookingStatus.PAID, after.getStatus());
    }

    @Test
    void testCancelCancelledBooking_Idempotent() {
        Booking b = createTestBooking(user1, BookingStatus.CANCELLED);
        assertDoesNotThrow(() -> bookingService.cancelBooking(b.getId(), user1.getId()));
        Booking after = bookingRepo.findById(b.getId()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, after.getStatus());
        assertEquals(0, cancellationRepo.count()); // Did not create cancellation record because returned early
    }

    @Test
    void testCancelBookingNotOwner_ThrowsForbidden() {
        Booking b = createTestBooking(user1, BookingStatus.PENDING);
        assertThrows(ForbiddenException.class, () -> bookingService.cancelBooking(b.getId(), user2.getId()));
    }

    @Test
    void testGetBookingHistory_PaginationAndSorting() {
        Booking b1 = createTestBooking(user1, BookingStatus.PENDING);
        bookingRepo.save(b1);
        
        try { Thread.sleep(1000); } catch (InterruptedException e) {}
        
        Booking b2 = createTestBooking(user1, BookingStatus.PAID);
        b2.setCreatedAt(Instant.now());
        bookingRepo.save(b2);

        PageRequest pr = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<BookingHistoryResponse> page = bookingService.getBookingHistory(user1.getId(), pr);
        
        assertEquals(2, page.getTotalElements());
        assertEquals(b2.getId(), page.getContent().get(0).getId()); // newer first
        assertEquals(b1.getId(), page.getContent().get(1).getId());
    }

    @Test
    void testGetBookingDetail_Success() {
        Booking b = createTestBooking(user1, BookingStatus.PENDING);
        BookingDetailResponse detail = bookingService.getBookingDetail(b.getId(), user1.getId());
        
        assertEquals(b.getId(), detail.getId());
        assertEquals(1, detail.getSeats().size());
        assertEquals("A1", detail.getSeats().get(0).getSeatCode());
    }

    @Test
    void testGetBookingDetail_NotOwner_ThrowsForbidden() {
        Booking b = createTestBooking(user1, BookingStatus.PENDING);
        assertThrows(ForbiddenException.class, () -> bookingService.getBookingDetail(b.getId(), user2.getId()));
    }

    @Test
    void testRaceCondition_CancelVsPayment() throws InterruptedException {
        Booking b = createTestBooking(user1, BookingStatus.PENDING);
        
        String paymentIdem = UUID.randomUUID().toString();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Exception> cancelError = new AtomicReference<>();
        AtomicReference<Exception> paymentError = new AtomicReference<>();

        executor.submit(() -> {
            try {
                latch.await();
                Thread.sleep((long) (Math.random() * 50));
                bookingService.cancelBooking(b.getId(), user1.getId());
            } catch (Exception e) {
                cancelError.set(e);
            }
        });

        executor.submit(() -> {
            try {
                latch.await();
                Thread.sleep((long) (Math.random() * 50));
                // processPayment transitions booking to PAID
                paymentService.processPayment(b.getId(), paymentIdem, "VNPAY");
            } catch (Exception e) {
                paymentError.set(e);
            }
        });

        latch.countDown();
        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);

        Booking after = bookingRepo.findById(b.getId()).orElseThrow();
        ShowtimeSeat afterSeat = showtimeSeatRepo.findById(seat1.getId()).orElseThrow();
        // System.out.println("Race outcome: " + after.getStatus());

        // Either cancel won or payment won.
        if (after.getStatus() == BookingStatus.PAID) {
            assertEquals(ShowtimeSeatStatus.BOOKED, afterSeat.getStatus());
            assertNotNull(cancelError.get());
            assertTrue(cancelError.get() instanceof ConflictException);
        } else if (after.getStatus() == BookingStatus.CANCELLED) {
            assertEquals(ShowtimeSeatStatus.AVAILABLE, afterSeat.getStatus());
            assertNotNull(paymentError.get());
            assertTrue(paymentError.get() instanceof ConflictException);
        } else {
            fail("Inconsistent state: " + after.getStatus());
        }
    }
}
