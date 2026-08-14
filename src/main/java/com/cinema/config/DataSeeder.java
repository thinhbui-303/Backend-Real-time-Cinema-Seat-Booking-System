package com.cinema.config;

import com.cinema.auth.entity.Role;
import com.cinema.auth.repository.RoleRepository;
import com.cinema.auth.entity.User;
import com.cinema.auth.repository.UserRepository;
import com.cinema.auth.enums.UserStatus;
import com.cinema.catalog.dto.CinemaRequest;
import com.cinema.catalog.dto.CinemaResponse;
import com.cinema.catalog.dto.MovieRequest;
import com.cinema.catalog.dto.MovieResponse;
import com.cinema.catalog.dto.RoomRequest;
import com.cinema.catalog.dto.RoomResponse;
import com.cinema.catalog.dto.SeatRequest;
import com.cinema.catalog.service.CinemaService;
import com.cinema.catalog.service.MovieService;
import com.cinema.catalog.service.RoomService;
import com.cinema.catalog.service.SeatService;
import com.cinema.showtime.dto.ShowtimeRequest;
import com.cinema.showtime.service.ShowtimeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    private final CinemaService cinemaService;
    private final RoomService roomService;
    private final SeatService seatService;
    private final MovieService movieService;
    private final ShowtimeService showtimeService;

    @Override
    public void run(String... args) throws Exception {
        if (userRepository.count() > 0) {
            log.info("Database already seeded. Skipping DataSeeder.");
            return;
        }

        log.info("Seeding data for dev profile...");

        // 1. Seed Roles & Users
        Role adminRole = roleRepository.findByCode("ADMIN").orElseThrow();
        Role staffRole = roleRepository.findByCode("STAFF").orElseThrow();
        Role customerRole = roleRepository.findByCode("CUSTOMER").orElseThrow();

        createUser("admin@test.com", "Admin User", adminRole);
        createUser("staff@test.com", "Staff User", staffRole);
        createUser("user1@test.com", "Customer One", customerRole);
        createUser("user2@test.com", "Customer Two", customerRole);

        // 2. Seed Cinema
        CinemaRequest cinemaReq = new CinemaRequest();
        cinemaReq.setName("Galaxy Cinema Central");
        cinemaReq.setAddress("123 Main St, City Center");
        cinemaReq.setStatus("ACTIVE");
        CinemaResponse cinema = cinemaService.createCinema(cinemaReq);

        // 3. Seed Rooms
        RoomRequest room1Req = new RoomRequest();
        room1Req.setCinemaId(cinema.getId());
        room1Req.setName("Room 1 - Standard");
        room1Req.setStatus("ACTIVE");
        RoomResponse room1 = roomService.createRoom(room1Req);

        RoomRequest room2Req = new RoomRequest();
        room2Req.setCinemaId(cinema.getId());
        room2Req.setName("Room 2 - VIP");
        room2Req.setStatus("ACTIVE");
        RoomResponse room2 = roomService.createRoom(room2Req);

        // 4. Seed Seats (10 seats per room)
        seedSeats(room1.getId());
        seedSeats(room2.getId());

        // 5. Seed Movies
        MovieRequest movie1Req = new MovieRequest();
        movie1Req.setTitle("Inception");
        movie1Req.setDescription("A thief who steals corporate secrets through the use of dream-sharing technology...");
        movie1Req.setDurationMinutes(148);
        movie1Req.setGenre("ACTION");
        movie1Req.setReleaseDate(java.time.LocalDate.of(2010, 7, 16));
        movie1Req.setStatus("ACTIVE");
        MovieResponse movie1 = movieService.createMovie(movie1Req);

        MovieRequest movie2Req = new MovieRequest();
        movie2Req.setTitle("The Matrix");
        movie2Req.setDescription("A computer hacker learns from mysterious rebels about the true nature of his reality...");
        movie2Req.setDurationMinutes(136);
        movie2Req.setGenre("SCI_FI");
        movie2Req.setReleaseDate(java.time.LocalDate.of(1999, 3, 31));
        movie2Req.setStatus("ACTIVE");
        MovieResponse movie2 = movieService.createMovie(movie2Req);

        // 6. Seed Showtimes (Different rooms to avoid overlap)
        java.time.LocalDateTime tomorrow = java.time.LocalDateTime.now().plusDays(1).truncatedTo(ChronoUnit.HOURS);

        ShowtimeRequest st1 = new ShowtimeRequest();
        st1.setMovieId(movie1.getId());
        st1.setRoomId(room1.getId());
        st1.setStartTime(tomorrow);
        st1.setEndTime(tomorrow.plusMinutes(150));
        st1.setBasePrice(new BigDecimal("100.00"));
        showtimeService.createShowtime(st1);

        ShowtimeRequest st2 = new ShowtimeRequest();
        st2.setMovieId(movie2.getId());
        st2.setRoomId(room2.getId());
        st2.setStartTime(tomorrow.plusHours(2)); // Overlap in time, but different room
        st2.setEndTime(tomorrow.plusHours(2).plusMinutes(140));
        st2.setBasePrice(new BigDecimal("120.00"));
        showtimeService.createShowtime(st2);

        log.info("DataSeeder completed successfully!");
    }

    private void createUser(String email, String fullName, Role role) {
        User user = new User();
        user.setPublicId(UUID.randomUUID().toString());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("password123")); // Default password
        user.setFullName(fullName);
        user.setRole(role);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(Instant.now());
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);
    }

    private void seedSeats(Long roomId) {
        // Create 4 Standard, 4 VIP, 2 Couple seats
        for (int i = 1; i <= 4; i++) {
            createSeat(roomId, "A" + i, "A", (short) i, "STANDARD");
        }
        for (int i = 1; i <= 4; i++) {
            createSeat(roomId, "B" + i, "B", (short) i, "VIP");
        }
        for (int i = 1; i <= 2; i++) {
            createSeat(roomId, "C" + i, "C", (short) i, "COUPLE");
        }
    }

    private void createSeat(Long roomId, String rowCol, String row, short num, String type) {
        SeatRequest req = new SeatRequest();
        req.setRoomId(roomId);
        req.setSeatRow(row);
        req.setSeatNumber(num);
        req.setSeatCode(rowCol);
        req.setSeatType(type);
        req.setIsActive(true);
        seatService.createSeat(req);
    }
}
