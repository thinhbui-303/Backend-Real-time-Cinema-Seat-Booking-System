package com.cinema.showtime.repository;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.enums.ShowtimeSeatStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.List;

@Repository
public interface ShowtimeSeatRepository extends JpaRepository<ShowtimeSeat, Long> {
    
    @EntityGraph(attributePaths = {"seat"})
    @Query("SELECT ss FROM ShowtimeSeat ss WHERE ss.showtime.id = :showtimeId ORDER BY ss.seat.seatRow ASC, ss.seat.seatNumber ASC")
    List<ShowtimeSeat> findByShowtimeIdOrderBySeat(@Param("showtimeId") Long showtimeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ShowtimeSeat s WHERE s.showtime.id = :showtimeId AND s.id IN :showtimeSeatIds ORDER BY s.id ASC")
    List<ShowtimeSeat> findAllForUpdate(@Param("showtimeId") Long showtimeId, @Param("showtimeSeatIds") List<Long> showtimeSeatIds);

    java.util.Optional<ShowtimeSeat> findByShowtimeIdAndId(Long showtimeId, Long id);
    
    java.util.Optional<ShowtimeSeat> findByShowtimeIdAndSeatId(Long showtimeId, Long seatId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ss FROM ShowtimeSeat ss WHERE ss.showtime.id = :showtimeId ORDER BY ss.id ASC")
    List<ShowtimeSeat> findByShowtimeIdForUpdate(@Param("showtimeId") Long showtimeId);

    // Lưu ý: Query này dùng JOIN với bảng hold_seats.
    // Hành vi mặc định của MySQL cho "FOR UPDATE" trên multi-table SELECT là khóa CẢ 2 bảng (showtime_seats và hold_seats).
    // Nếu gặp lock contention không rõ nguyên nhân trên hold_seats, đây có thể là nguyên nhân.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ss FROM ShowtimeSeat ss JOIN HoldSeat hs ON hs.id.showtimeSeatId = ss.id WHERE hs.id.holdId = :holdId ORDER BY ss.id ASC")
    List<ShowtimeSeat> findByHoldIdForUpdate(@Param("holdId") Long holdId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ss FROM ShowtimeSeat ss JOIN BookingSeat bs ON bs.id.showtimeSeatId = ss.id WHERE bs.id.bookingId = :bookingId ORDER BY ss.id ASC")
    List<ShowtimeSeat> findByBookingIdForUpdate(@Param("bookingId") Long bookingId);
}
