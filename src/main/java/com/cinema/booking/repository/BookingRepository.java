package com.cinema.booking.repository;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.enums.BookingStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {
    Optional<Booking> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT DISTINCT b.id FROM Booking b JOIN BookingSeat bs ON bs.booking.id = b.id WHERE bs.showtimeSeat.id IN :seatIds AND b.status IN :statuses")
    List<Long> findBookingIdsBySeatIdsAndStatusIn(@Param("seatIds") List<Long> seatIds, @Param("statuses") List<BookingStatus> statuses);

    boolean existsByShowtimeIdAndStatusIn(Long showtimeId, List<BookingStatus> statuses);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"showtime", "showtime.movie"})
    org.springframework.data.domain.Page<Booking> findByUserId(Long userId, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"showtime", "showtime.movie"})
    @Query("SELECT b FROM Booking b WHERE b.id = :id")
    Optional<Booking> findByIdWithDetails(@Param("id") Long id);
}
