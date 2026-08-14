package com.cinema.catalog.service;
import com.cinema.catalog.enums.SeatType;
import com.cinema.catalog.entity.Seat;
import com.cinema.catalog.entity.Room;
import com.cinema.catalog.repository.SeatRepository;
import com.cinema.catalog.repository.RoomRepository;
import com.cinema.catalog.enums.SeatType;

import com.cinema.catalog.entity.Seat;
import com.cinema.catalog.repository.SeatRepository;
import com.cinema.catalog.dto.BulkSeatRequest;
import com.cinema.catalog.dto.SeatRequest;
import com.cinema.catalog.dto.SeatResponse;
import com.cinema.common.DatabaseExceptionHandler;
import com.cinema.catalog.repository.RoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeatService {
    private final SeatRepository seatRepository;
    private final RoomRepository roomRepository;
    private final DatabaseExceptionHandler dbExceptionHandler;

    public SeatResponse createSeat(SeatRequest request) {
        return dbExceptionHandler.execute(() -> {
            Seat seat = new Seat();
            BeanUtils.copyProperties(request, seat);
            seat.setRoom(roomRepository.findById(request.getRoomId()).orElseThrow(() -> new RuntimeException("Room not found")));
            if(request.getSeatType() == null) seat.setSeatType(SeatType.STANDARD);
            else seat.setSeatType(SeatType.valueOf(request.getSeatType()));
            seat = seatRepository.save(seat);
            return mapToResponse(seat);
        });
    }

    @Transactional
    public List<SeatResponse> createBulkSeats(Long roomId, BulkSeatRequest request) {
        return dbExceptionHandler.execute(() -> {
            List<Seat> seats = new ArrayList<>();
            for (String row : request.getRows()) {
                for (int i = 1; i <= request.getSeatsPerRow(); i++) {
                    Seat seat = new Seat();
                    seat.setRoom(roomRepository.findById(roomId).orElseThrow(() -> new RuntimeException("Room not found")));
                    seat.setSeatRow(row);
                    seat.setSeatNumber((short) i);
                    seat.setSeatCode(row + i);
                    seat.setSeatType(request.getSeatType() != null ? SeatType.valueOf(request.getSeatType()) : SeatType.STANDARD);
                    seat.setIsActive(true);
                    seats.add(seat);
                }
            }
            seats = seatRepository.saveAll(seats);
            return seats.stream().map(this::mapToResponse).collect(Collectors.toList());
        });
    }

    public SeatResponse updateSeat(Long id, SeatRequest request) {
        return dbExceptionHandler.execute(() -> {
            Seat seat = seatRepository.findById(id).orElseThrow(() -> new RuntimeException("Seat not found"));
            BeanUtils.copyProperties(request, seat);
            seat.setRoom(roomRepository.findById(request.getRoomId()).orElseThrow(() -> new RuntimeException("Room not found")));
            if(request.getSeatType() != null) seat.setSeatType(SeatType.valueOf(request.getSeatType()));
            seat = seatRepository.save(seat);
            return mapToResponse(seat);
        });
    }

    public void deleteSeat(Long id) {
        dbExceptionHandler.execute(() -> seatRepository.deleteById(id));
    }
    
    public SeatResponse getSeat(Long id) {
        return mapToResponse(seatRepository.findById(id).orElseThrow(() -> new RuntimeException("Seat not found")));
    }

    public List<SeatResponse> getSeatsByRoom(Long roomId) {
        return seatRepository.findAll().stream()
                .filter(s -> s.getRoom() != null && s.getRoom().getId().equals(roomId))
                .map(this::mapToResponse).collect(Collectors.toList());
    }

    private SeatResponse mapToResponse(Seat seat) {
        SeatResponse res = new SeatResponse();
        BeanUtils.copyProperties(seat, res);
        if (seat.getRoom() != null) res.setRoomId(seat.getRoom().getId());
        if (seat.getSeatType() != null) res.setSeatType(seat.getSeatType().name());
        return res;
    }
}