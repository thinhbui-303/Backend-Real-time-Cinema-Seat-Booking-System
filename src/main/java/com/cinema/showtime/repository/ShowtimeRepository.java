package com.cinema.showtime.repository;
import com.cinema.showtime.entity.Showtime;
import com.cinema.showtime.enums.ShowtimeStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {
    @EntityGraph(attributePaths = {"movie", "room", "room.cinema"})
    @Query("SELECT s FROM Showtime s WHERE s.status != 'CANCELLED' AND " +
           "(:movieId IS NULL OR s.movie.id = :movieId) AND " +
           "(:cinemaId IS NULL OR s.room.cinema.id = :cinemaId) AND " +
           "(:startDate IS NULL OR (s.startTime >= :startDate AND s.startTime <= :endDate))")
    List<Showtime> findShowtimesByFilters(
            @Param("movieId") Long movieId, 
            @Param("cinemaId") Long cinemaId, 
            @Param("startDate") LocalDateTime startDate,
            @Param("endDate") LocalDateTime endDate);
}
