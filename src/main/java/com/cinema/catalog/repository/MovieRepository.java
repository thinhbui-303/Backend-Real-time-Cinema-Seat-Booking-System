package com.cinema.catalog.repository;
import com.cinema.catalog.entity.Movie;
import com.cinema.catalog.enums.MovieStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

@Repository
public interface MovieRepository extends JpaRepository<Movie, Long> {
    @Query("SELECT m FROM Movie m WHERE (:status IS NULL OR m.status = :status) AND (:genre IS NULL OR m.genre = :genre)")
    List<Movie> findMoviesByFilters(@Param("status") MovieStatus status, @Param("genre") String genre);
}
