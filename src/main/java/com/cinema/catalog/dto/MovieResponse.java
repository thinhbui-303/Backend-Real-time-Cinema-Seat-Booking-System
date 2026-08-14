package com.cinema.catalog.dto;
import lombok.Data;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class MovieResponse {
    private Long id;
    private String title;
    private String description;
    private int durationMinutes;
    private String genre;
    private String director;
    private String movieCast;
    private LocalDate releaseDate;
    private String posterUrl;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}