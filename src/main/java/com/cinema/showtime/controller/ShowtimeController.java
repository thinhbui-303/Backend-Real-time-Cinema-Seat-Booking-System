package com.cinema.showtime.controller;
import com.cinema.showtime.entity.Showtime;

import com.cinema.showtime.dto.PublicShowtimeResponse;
import com.cinema.showtime.dto.ShowtimeSeatMapResponse;
import com.cinema.showtime.service.ShowtimeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

import java.util.List;

@RestController
@RequestMapping("/showtimes")
@RequiredArgsConstructor
public class ShowtimeController {
    private final ShowtimeService showtimeService;

    @GetMapping
    public List<PublicShowtimeResponse> getShowtimes(
            @RequestParam(required = false) Long movieId,
            @RequestParam(required = false) Long cinemaId,
            @RequestParam(required = false) LocalDate date) {
        return showtimeService.getPublicShowtimes(movieId, cinemaId, date);
    }

    @GetMapping("/{id}/seat-map")
    public List<ShowtimeSeatMapResponse> getSeatMap(@PathVariable Long id) {
        return showtimeService.getSeatMap(id);
    }
}
