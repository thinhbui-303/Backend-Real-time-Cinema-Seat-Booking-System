package com.cinema.catalog.dto;
import lombok.Data;
import java.time.LocalDateTime;

@Data
public class CinemaResponse {
    private Long id;
    private String name;
    private String address;
    private String description;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}