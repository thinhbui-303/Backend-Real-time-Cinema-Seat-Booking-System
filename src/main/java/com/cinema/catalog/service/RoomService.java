package com.cinema.catalog.service;
import com.cinema.catalog.enums.RoomStatus;
import com.cinema.catalog.entity.Room;
import com.cinema.catalog.entity.Cinema;
import com.cinema.catalog.repository.RoomRepository;
import com.cinema.catalog.repository.CinemaRepository;
import com.cinema.catalog.enums.RoomStatus;

import com.cinema.catalog.entity.Room;
import com.cinema.catalog.repository.RoomRepository;
import com.cinema.catalog.dto.RoomRequest;
import com.cinema.catalog.dto.RoomResponse;
import com.cinema.common.DatabaseExceptionHandler;
import com.cinema.catalog.repository.CinemaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoomService {
    private final RoomRepository roomRepository;
    private final CinemaRepository cinemaRepository;
    private final DatabaseExceptionHandler dbExceptionHandler;

    public RoomResponse createRoom(RoomRequest request) {
        return dbExceptionHandler.execute(() -> {
            Room room = new Room();
            BeanUtils.copyProperties(request, room);
            room.setCinema(cinemaRepository.findById(request.getCinemaId()).orElseThrow(() -> new RuntimeException("Cinema not found")));
            if(request.getStatus() == null) room.setStatus(RoomStatus.ACTIVE);
            else room.setStatus(RoomStatus.valueOf(request.getStatus()));
            room = roomRepository.save(room);
            return mapToResponse(room);
        });
    }

    public RoomResponse updateRoom(Long id, RoomRequest request) {
        return dbExceptionHandler.execute(() -> {
            Room room = roomRepository.findById(id).orElseThrow(() -> new RuntimeException("Room not found"));
            room.setCinema(cinemaRepository.findById(request.getCinemaId()).orElseThrow(() -> new RuntimeException("Cinema not found")));
            room.setName(request.getName());
            if(request.getStatus() != null) room.setStatus(RoomStatus.valueOf(request.getStatus()));
            room = roomRepository.save(room);
            return mapToResponse(room);
        });
    }

    public void deleteRoom(Long id) {
        dbExceptionHandler.execute(() -> roomRepository.deleteById(id));
    }
    
    public RoomResponse getRoom(Long id) {
        return mapToResponse(roomRepository.findById(id).orElseThrow(() -> new RuntimeException("Room not found")));
    }

    public List<RoomResponse> getAllRooms() {
        return roomRepository.findAll().stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    private RoomResponse mapToResponse(Room room) {
        RoomResponse res = new RoomResponse();
        BeanUtils.copyProperties(room, res);
        if(room.getCinema() != null) res.setCinemaId(room.getCinema().getId());
        if(room.getStatus() != null) res.setStatus(room.getStatus().name());
        return res;
    }
}