package com.cinema.booking.repository;
import com.cinema.booking.entity.BookingSeat;
import com.cinema.booking.entity.BookingSeatId;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingSeatRepository extends JpaRepository<BookingSeat, BookingSeatId> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"showtimeSeat", "showtimeSeat.seat"})
    List<BookingSeat> findByBookingId(Long bookingId);
}
