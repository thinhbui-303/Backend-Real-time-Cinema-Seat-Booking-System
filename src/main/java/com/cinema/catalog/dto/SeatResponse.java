package com.cinema.catalog.dto;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class SeatResponse {
    private Long id;
    private Long roomId;
    private String seatRow;
    private Short seatNumber;
    private String seatCode;
    private String seatType;
    private Boolean isActive;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}