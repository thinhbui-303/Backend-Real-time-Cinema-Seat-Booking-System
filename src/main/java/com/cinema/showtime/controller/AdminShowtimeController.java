package com.cinema.showtime.controller;
import com.cinema.showtime.entity.Showtime;

import com.cinema.showtime.dto.ShowtimeRequest;
import com.cinema.showtime.dto.ShowtimeResponse;
import com.cinema.showtime.service.ShowtimeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/admin/showtimes")
@RequiredArgsConstructor
@Tag(name = "Admin Showtime Management", description = "Admin API for managing showtimes")
public class AdminShowtimeController {
    private final ShowtimeService showtimeService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new showtime", description = "Creates a new showtime and generates all associated showtime seats.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Showtime successfully created", content = @Content(schema = @Schema(implementation = ShowtimeResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data", content = @Content),
            @ApiResponse(responseCode = "404", description = "Movie or Room not found", content = @Content)
    })
    public ShowtimeResponse createShowtime(
            @Parameter(description = "Showtime request payload containing movie, room, times, and price")
            @Valid @RequestBody ShowtimeRequest request) {
        return showtimeService.createShowtime(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing showtime", description = "Updates an existing showtime. Changing room is not supported. Fails with 409 if active holds or bookings exist.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Showtime successfully updated", content = @Content(schema = @Schema(implementation = ShowtimeResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data", content = @Content),
            @ApiResponse(responseCode = "404", description = "Showtime not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Showtime has active bookings or holds", content = @Content)
    })
    public ShowtimeResponse updateShowtime(
            @Parameter(description = "Showtime ID") @PathVariable Long id,
            @Parameter(description = "Updated showtime request payload") @Valid @RequestBody ShowtimeRequest request) {
        return showtimeService.updateShowtime(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancel a showtime", description = "Soft deletes a showtime by changing its status to CANCELLED. Fails with 409 if active holds or bookings exist.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Showtime successfully cancelled", content = @Content),
            @ApiResponse(responseCode = "404", description = "Showtime not found", content = @Content),
            @ApiResponse(responseCode = "409", description = "Showtime has active bookings or holds", content = @Content)
    })
    public void deleteShowtime(
            @Parameter(description = "Showtime ID") @PathVariable Long id) {
        showtimeService.deleteShowtime(id);
    }
}
