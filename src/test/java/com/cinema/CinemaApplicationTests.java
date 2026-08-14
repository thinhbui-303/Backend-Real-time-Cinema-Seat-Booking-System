package com.cinema;

import com.cinema.auth.repository.*;
import com.cinema.catalog.repository.*;
import com.cinema.showtime.repository.*;
import com.cinema.hold.repository.*;
import com.cinema.booking.repository.*;
import com.cinema.payment.repository.*;
import com.cinema.cancellation.repository.*;
import com.cinema.common.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class CinemaApplicationTests {

    @Autowired RoleRepository roleRepo;
    @Autowired UserRepository userRepo;
    @Autowired MovieRepository movieRepo;
    @Autowired CinemaRepository cinemaRepo;
    @Autowired RoomRepository roomRepo;
    @Autowired SeatRepository seatRepo;
    @Autowired ShowtimeRepository showtimeRepo;
    @Autowired ShowtimeSeatRepository showtimeSeatRepo;
    @Autowired HoldRepository holdRepo;
    @Autowired HoldSeatRepository holdSeatRepo;
    @Autowired BookingRepository bookingRepo;
    @Autowired BookingSeatRepository bookingSeatRepo;
    @Autowired PaymentRepository paymentRepo;
    @Autowired BookingCancellationRepository cancellationRepo;
    @Autowired SeatStatusHistoryRepository historyRepo;

    @Test
    void contextLoadsAndRepositoriesWork() {
        System.out.println("Role count: " + roleRepo.count());
        System.out.println("User count: " + userRepo.count());
        System.out.println("Movie count: " + movieRepo.count());
        System.out.println("Cinema count: " + cinemaRepo.count());
        System.out.println("Room count: " + roomRepo.count());
        System.out.println("Seat count: " + seatRepo.count());
        System.out.println("Showtime count: " + showtimeRepo.count());
        System.out.println("ShowtimeSeat count: " + showtimeSeatRepo.count());
        System.out.println("Hold count: " + holdRepo.count());
        System.out.println("HoldSeat count: " + holdSeatRepo.count());
        System.out.println("Booking count: " + bookingRepo.count());
        System.out.println("BookingSeat count: " + bookingSeatRepo.count());
        System.out.println("Payment count: " + paymentRepo.count());
        System.out.println("BookingCancellation count: " + cancellationRepo.count());
        System.out.println("SeatStatusHistory count: " + historyRepo.count());
        
        assertNotNull(roleRepo);
    }
}
