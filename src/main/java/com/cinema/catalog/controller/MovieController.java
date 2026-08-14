package com.cinema.catalog.controller;
import com.cinema.catalog.entity.Movie;

import com.cinema.catalog.enums.MovieStatus;
import com.cinema.catalog.dto.MovieResponse;
import com.cinema.catalog.service.MovieService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/movies")
@RequiredArgsConstructor
public class MovieController {
    private final MovieService movieService;

    @GetMapping
    public List<MovieResponse> getMovies(
            @RequestParam(required = false) MovieStatus status,
            @RequestParam(required = false) String genre) {
        return movieService.getMovies(status, genre);
    }

    @GetMapping("/{id}")
    public MovieResponse getMovie(@PathVariable Long id) {
        return movieService.getMovie(id);
    }
}
