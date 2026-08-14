package com.cinema.catalog.controller;
import com.cinema.catalog.entity.Movie;
import com.cinema.catalog.entity.Movie;

import com.cinema.catalog.dto.MovieRequest;
import com.cinema.catalog.dto.MovieResponse;
import com.cinema.catalog.service.MovieService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/admin/movies")
@RequiredArgsConstructor
@Tag(name = "Admin Movie Management", description = "Admin API for managing movies")
public class AdminMovieController {
    private final MovieService movieService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MovieResponse create(@Valid @RequestBody MovieRequest request) {
        return movieService.createMovie(request);
    }

    @PutMapping("/{id}")
    public MovieResponse update(@PathVariable Long id, @Valid @RequestBody MovieRequest request) {
        return movieService.updateMovie(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        movieService.deleteMovie(id);
    }

    @GetMapping("/{id}")
    public MovieResponse get(@PathVariable Long id) {
        return movieService.getMovie(id);
    }

    @GetMapping
    public List<MovieResponse> getAll() {
        return movieService.getMovies(null, null);
    }
}