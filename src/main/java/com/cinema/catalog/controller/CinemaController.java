package com.cinema.catalog.controller;
import com.cinema.catalog.entity.Cinema;

import com.cinema.catalog.dto.CinemaResponse;
import com.cinema.catalog.service.CinemaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/cinemas")
@RequiredArgsConstructor
public class CinemaController {
    private final CinemaService cinemaService;

    @GetMapping
    public List<CinemaResponse> getCinemas() {
        return cinemaService.getAllCinemas();
    }

    @GetMapping("/{id}")
    public CinemaResponse getCinema(@PathVariable Long id) {
        return cinemaService.getCinema(id);
    }
}
