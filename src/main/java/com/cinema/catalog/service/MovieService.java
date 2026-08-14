package com.cinema.catalog.service;
import com.cinema.catalog.enums.MovieStatus;
import com.cinema.catalog.entity.Movie;
import com.cinema.catalog.repository.MovieRepository;
import com.cinema.catalog.enums.MovieStatus;

import com.cinema.catalog.entity.Movie;
import com.cinema.catalog.repository.MovieRepository;
import com.cinema.catalog.dto.MovieRequest;
import com.cinema.catalog.dto.MovieResponse;
import com.cinema.common.DatabaseExceptionHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MovieService {
    private final MovieRepository movieRepository;
    private final DatabaseExceptionHandler dbExceptionHandler;

    public MovieResponse createMovie(MovieRequest request) {
        return dbExceptionHandler.execute(() -> {
            Movie movie = new Movie();
            BeanUtils.copyProperties(request, movie);
            if(request.getDurationMinutes() > 0) movie.setDurationMinutes((short) request.getDurationMinutes());
            if(request.getStatus() == null) movie.setStatus(MovieStatus.ACTIVE);
            else movie.setStatus(MovieStatus.valueOf(request.getStatus()));
            movie = movieRepository.save(movie);
            return mapToResponse(movie);
        });
    }

    public MovieResponse updateMovie(Long id, MovieRequest request) {
        return dbExceptionHandler.execute(() -> {
            Movie movie = movieRepository.findById(id).orElseThrow(() -> new RuntimeException("Movie not found"));
            BeanUtils.copyProperties(request, movie);
            if(request.getDurationMinutes() > 0) movie.setDurationMinutes((short) request.getDurationMinutes());
            if(request.getStatus() != null) movie.setStatus(MovieStatus.valueOf(request.getStatus()));
            movie = movieRepository.save(movie);
            return mapToResponse(movie);
        });
    }

    public void deleteMovie(Long id) {
        dbExceptionHandler.execute(() -> movieRepository.deleteById(id));
    }
    
    public MovieResponse getMovie(Long id) {
        return mapToResponse(movieRepository.findById(id).orElseThrow(() -> new com.cinema.exception.ResourceNotFoundException("Movie not found")));
    }

    public List<MovieResponse> getMovies(MovieStatus status, String genre) {
        return movieRepository.findMoviesByFilters(status, genre).stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    private MovieResponse mapToResponse(Movie movie) {
        MovieResponse res = new MovieResponse();
        BeanUtils.copyProperties(movie, res);
        if(movie.getStatus() != null) res.setStatus(movie.getStatus().name());
        return res;
    }
}