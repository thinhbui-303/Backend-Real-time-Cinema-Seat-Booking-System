package com.cinema.catalog.controller;
import com.cinema.catalog.entity.Seat;
import com.cinema.catalog.entity.Seat;

import com.cinema.catalog.dto.BulkSeatRequest;
import com.cinema.catalog.dto.SeatRequest;
import com.cinema.catalog.dto.SeatResponse;
import com.cinema.catalog.service.SeatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Tag(name = "Admin Seat Management", description = "Admin API for managing seats")
public class AdminSeatController {
    private final SeatService seatService;

    @PostMapping("/seats")
    @ResponseStatus(HttpStatus.CREATED)
    public SeatResponse createSeat(@Valid @RequestBody SeatRequest request) {
        return seatService.createSeat(request);
    }

    @PostMapping("/rooms/{roomId}/seats/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    public List<SeatResponse> createBulkSeats(@PathVariable Long roomId, @Valid @RequestBody BulkSeatRequest request) {
        return seatService.createBulkSeats(roomId, request);
    }

    @PutMapping("/seats/{id}")
    public SeatResponse updateSeat(@PathVariable Long id, @Valid @RequestBody SeatRequest request) {
        return seatService.updateSeat(id, request);
    }

    @DeleteMapping("/seats/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSeat(@PathVariable Long id) {
        seatService.deleteSeat(id);
    }

    @GetMapping("/seats/{id}")
    public SeatResponse getSeat(@PathVariable Long id) {
        return seatService.getSeat(id);
    }

    @GetMapping("/rooms/{roomId}/seats")
    public List<SeatResponse> getSeatsByRoom(@PathVariable Long roomId) {
        return seatService.getSeatsByRoom(roomId);
    }
}