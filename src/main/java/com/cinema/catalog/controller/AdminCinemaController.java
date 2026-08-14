package com.cinema.catalog.controller;
import com.cinema.catalog.entity.Cinema;
import com.cinema.catalog.entity.Cinema;

import com.cinema.catalog.dto.CinemaRequest;
import com.cinema.catalog.dto.CinemaResponse;
import com.cinema.catalog.service.CinemaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/admin/cinemas")
@RequiredArgsConstructor
@Tag(name = "Admin Cinema Management", description = "Admin API for managing cinemas")
public class AdminCinemaController {
    private final CinemaService cinemaService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CinemaResponse create(@Valid @RequestBody CinemaRequest request) {
        return cinemaService.createCinema(request);
    }

    @PutMapping("/{id}")
    public CinemaResponse update(@PathVariable Long id, @Valid @RequestBody CinemaRequest request) {
        return cinemaService.updateCinema(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        cinemaService.deleteCinema(id);
    }

    @GetMapping("/{id}")
    public CinemaResponse get(@PathVariable Long id) {
        return cinemaService.getCinema(id);
    }

    @GetMapping
    public List<CinemaResponse> getAll() {
        return cinemaService.getAllCinemas();
    }
}