package com.cinema.integration;

import com.cinema.auth.entity.Role;
import com.cinema.auth.repository.RoleRepository;
import com.cinema.auth.entity.User;
import com.cinema.auth.repository.UserRepository;
import com.cinema.auth.enums.UserStatus;
import com.cinema.auth.dto.AuthResponse;
import com.cinema.auth.dto.LoginRequest;
import com.cinema.auth.dto.RegisterRequest;
import com.cinema.booking.dto.BookingResponse;
import com.cinema.catalog.dto.*;
import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.payment.dto.PaymentRequest;
import com.cinema.payment.dto.PaymentResponse;
import com.cinema.showtime.dto.PublicShowtimeResponse;
import com.cinema.showtime.dto.ShowtimeRequest;
import com.cinema.showtime.dto.ShowtimeResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.task.scheduling.enabled=false")
@Testcontainers
public class FullFlowIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String adminToken;
    private String customerToken;

    @BeforeEach
    void setupAdminAndCustomer() {
        // Create Admin directly via Repository
        if (userRepository.findByEmail("admin_it@test.com").isEmpty()) {
            Role adminRole = roleRepository.findByCode("ADMIN").orElseGet(() -> {
                Role r = new Role();
                r.setCode("ADMIN");
                return roleRepository.save(r);
            });
            User admin = new User();
            admin.setPublicId(UUID.randomUUID().toString());
            admin.setEmail("admin_it@test.com");
            admin.setPasswordHash(passwordEncoder.encode("admin123"));
            admin.setFullName("System Admin IT");
            admin.setRole(adminRole);
            admin.setStatus(UserStatus.ACTIVE);
            admin.setCreatedAt(Instant.now());
            admin.setUpdatedAt(Instant.now());
            userRepository.save(admin);
        }

        // Login as Admin
        LoginRequest adminLogin = new LoginRequest();
        adminLogin.setEmail("admin_it@test.com");
        adminLogin.setPassword("admin123");
        ResponseEntity<AuthResponse> adminRes = restTemplate.postForEntity("/auth/login", adminLogin, AuthResponse.class);
        assertEquals(HttpStatus.OK, adminRes.getStatusCode());
        adminToken = adminRes.getBody().getAccessToken();

        // Register and Login as Customer
        String custEmail = "customer_" + UUID.randomUUID().toString().substring(0, 8) + "@test.com";
        RegisterRequest register = new RegisterRequest();
        register.setEmail(custEmail);
        register.setPassword("cust123");
        register.setFullName("Customer IT");
        ResponseEntity<Void> regRes = restTemplate.postForEntity("/auth/register", register, Void.class);
        assertEquals(HttpStatus.CREATED, regRes.getStatusCode());

        LoginRequest custLogin = new LoginRequest();
        custLogin.setEmail(custEmail);
        custLogin.setPassword("cust123");
        ResponseEntity<AuthResponse> custRes = restTemplate.postForEntity("/auth/login", custLogin, AuthResponse.class);
        assertEquals(HttpStatus.OK, custRes.getStatusCode());
        customerToken = custRes.getBody().getAccessToken();
    }

    private HttpHeaders createHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void testFullBookingFlow() {
        // ==========================================
        // 1. ADMIN CREATES ENTITIES
        // ==========================================
        // Cinema
        CinemaRequest cinemaReq = new CinemaRequest();
        cinemaReq.setName("Integration Cinema");
        cinemaReq.setAddress("IT Address");
        cinemaReq.setStatus("ACTIVE");
        HttpEntity<CinemaRequest> cinemaEntity = new HttpEntity<>(cinemaReq, createHeaders(adminToken));
        ResponseEntity<CinemaResponse> cinemaRes = restTemplate.exchange("/admin/cinemas", HttpMethod.POST, cinemaEntity, CinemaResponse.class);
        assertEquals(HttpStatus.CREATED, cinemaRes.getStatusCode());
        Long cinemaId = cinemaRes.getBody().getId();

        // Room
        RoomRequest roomReq = new RoomRequest();
        roomReq.setCinemaId(cinemaId);
        roomReq.setName("IT Room");
        roomReq.setStatus("ACTIVE");
        HttpEntity<RoomRequest> roomEntity = new HttpEntity<>(roomReq, createHeaders(adminToken));
        ResponseEntity<RoomResponse> roomRes = restTemplate.exchange("/admin/rooms", HttpMethod.POST, roomEntity, RoomResponse.class);
        assertEquals(HttpStatus.CREATED, roomRes.getStatusCode());
        Long roomId = roomRes.getBody().getId();

        // Seats (2 seats)
        BulkSeatRequest bulkSeatReq = new BulkSeatRequest();
        bulkSeatReq.setRows(List.of("A"));
        bulkSeatReq.setSeatsPerRow(2);
        bulkSeatReq.setSeatType("STANDARD");
        HttpEntity<BulkSeatRequest> bulkSeatEntity = new HttpEntity<>(bulkSeatReq, createHeaders(adminToken));
        ResponseEntity<List> seatsRes = restTemplate.exchange("/admin/rooms/" + roomId + "/seats/bulk", HttpMethod.POST, bulkSeatEntity, List.class);
        assertEquals(HttpStatus.CREATED, seatsRes.getStatusCode());

        // Movie
        MovieRequest movieReq = new MovieRequest();
        movieReq.setTitle("IT Movie");
        movieReq.setDescription("Integration testing movie");
        movieReq.setDurationMinutes(120);
        movieReq.setGenre("ACTION");
        movieReq.setReleaseDate(java.time.LocalDate.now());
        movieReq.setStatus("ACTIVE");
        HttpEntity<MovieRequest> movieEntity = new HttpEntity<>(movieReq, createHeaders(adminToken));
        ResponseEntity<MovieResponse> movieRes = restTemplate.exchange("/admin/movies", HttpMethod.POST, movieEntity, MovieResponse.class);
        assertEquals(HttpStatus.CREATED, movieRes.getStatusCode());
        Long movieId = movieRes.getBody().getId();

        // Showtime
        ShowtimeRequest stReq = new ShowtimeRequest();
        stReq.setMovieId(movieId);
        stReq.setRoomId(roomId);
        stReq.setStartTime(java.time.LocalDateTime.now().plusDays(2));
        stReq.setEndTime(java.time.LocalDateTime.now().plusDays(2).plusHours(2));
        stReq.setBasePrice(new BigDecimal("100.00"));
        HttpEntity<ShowtimeRequest> stEntity = new HttpEntity<>(stReq, createHeaders(adminToken));
        ResponseEntity<ShowtimeResponse> stRes = restTemplate.exchange("/admin/showtimes", HttpMethod.POST, stEntity, ShowtimeResponse.class);
        assertEquals(HttpStatus.CREATED, stRes.getStatusCode());
        Long showtimeId = stRes.getBody().getId();

        // ==========================================
        // 2. CUSTOMER BROWSES & HOLDS
        // ==========================================
        ResponseEntity<List<PublicShowtimeResponse>> publicStRes = restTemplate.exchange(
                "/showtimes?movieId=" + movieId,
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<List<PublicShowtimeResponse>>() {}
        );
        assertEquals(HttpStatus.OK, publicStRes.getStatusCode());
        assertFalse(publicStRes.getBody().isEmpty());

        // Fetch seat map
        ResponseEntity<List<com.cinema.showtime.dto.ShowtimeSeatMapResponse>> seatMapRes = restTemplate.exchange(
                "/showtimes/" + showtimeId + "/seat-map",
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<List<com.cinema.showtime.dto.ShowtimeSeatMapResponse>>() {}
        );
        assertEquals(HttpStatus.OK, seatMapRes.getStatusCode());
        Long seatToHold = seatMapRes.getBody().get(0).getId();

        // Hold
        String idempotencyKeyHold = UUID.randomUUID().toString();
        HoldRequest holdReq = new HoldRequest();
        holdReq.setShowtimeId(showtimeId);
        holdReq.setShowtimeSeatIds(List.of(seatToHold));
        holdReq.setIdempotencyKey(idempotencyKeyHold);
        HttpEntity<HoldRequest> holdEntity = new HttpEntity<>(holdReq, createHeaders(customerToken));
        ResponseEntity<HoldResponse> holdRes = restTemplate.exchange("/holds", HttpMethod.POST, holdEntity, HoldResponse.class);
        assertEquals(HttpStatus.CREATED, holdRes.getStatusCode());
        Long holdId = holdRes.getBody().getId();

        // ==========================================
        // 3. CUSTOMER BOOKS
        // ==========================================
        String idempotencyKeyBook = UUID.randomUUID().toString();
        com.cinema.booking.dto.BookingHoldRequest bookReq = new com.cinema.booking.dto.BookingHoldRequest();
        bookReq.setHoldId(holdId);
        bookReq.setIdempotencyKey(idempotencyKeyBook);
        HttpEntity<com.cinema.booking.dto.BookingHoldRequest> bookEntity = new HttpEntity<>(bookReq, createHeaders(customerToken));
        ResponseEntity<BookingResponse> bookRes = restTemplate.exchange("/bookings/hold", HttpMethod.POST, bookEntity, BookingResponse.class);
        assertEquals(HttpStatus.CREATED, bookRes.getStatusCode());
        assertEquals("PENDING", bookRes.getBody().getStatus());
        Long bookingId = bookRes.getBody().getId();

        // ==========================================
        // 4. CUSTOMER PAYS
        // ==========================================
        String idempotencyKeyPay = UUID.randomUUID().toString();
        PaymentRequest payReq = new PaymentRequest();
        payReq.setBookingId(bookingId);
        payReq.setMethod("CREDIT_CARD");
        payReq.setIdempotencyKey(idempotencyKeyPay);
        HttpEntity<PaymentRequest> payEntity = new HttpEntity<>(payReq, createHeaders(customerToken));
        ResponseEntity<PaymentResponse> payRes = restTemplate.exchange("/customer/payments", HttpMethod.POST, payEntity, PaymentResponse.class);
        
        assertEquals(HttpStatus.OK, payRes.getStatusCode());
        assertEquals("SUCCESS", payRes.getBody().getStatus());

        // Verify booking status changed to PAID
        // Since we don't have a public GET booking endpoint yet, we can check seat map to ensure seat is BOOKED
        ResponseEntity<List<com.cinema.showtime.dto.ShowtimeSeatMapResponse>> finalSeatMapRes = restTemplate.exchange(
                "/showtimes/" + showtimeId + "/seat-map",
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<List<com.cinema.showtime.dto.ShowtimeSeatMapResponse>>() {}
        );
        assertEquals(HttpStatus.OK, finalSeatMapRes.getStatusCode());
        String finalSeatStatus = finalSeatMapRes.getBody().stream()
                .filter(s -> s.getId().equals(seatToHold))
                .findFirst().get().getStatus();
        assertEquals("BOOKED", finalSeatStatus);
    }
}
