package com.cinema.catalog.dto;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class RoomResponse {
    private Long id;
    private Long cinemaId;
    private String name;
    private Short totalSeats;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}