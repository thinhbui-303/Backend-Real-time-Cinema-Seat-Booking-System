package com.cinema.catalog.controller;
import com.cinema.catalog.entity.Room;
import com.cinema.catalog.entity.Room;

import com.cinema.catalog.dto.RoomRequest;
import com.cinema.catalog.dto.RoomResponse;
import com.cinema.catalog.service.RoomService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/admin/rooms")
@RequiredArgsConstructor
@Tag(name = "Admin Room Management", description = "Admin API for managing rooms")
public class AdminRoomController {
    private final RoomService roomService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoomResponse create(@Valid @RequestBody RoomRequest request) {
        return roomService.createRoom(request);
    }

    @PutMapping("/{id}")
    public RoomResponse update(@PathVariable Long id, @Valid @RequestBody RoomRequest request) {
        return roomService.updateRoom(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        roomService.deleteRoom(id);
    }

    @GetMapping("/{id}")
    public RoomResponse get(@PathVariable Long id) {
        return roomService.getRoom(id);
    }

    @GetMapping
    public List<RoomResponse> getAll() {
        return roomService.getAllRooms();
    }
}