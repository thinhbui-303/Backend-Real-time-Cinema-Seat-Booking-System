package com.cinema.catalog.dto;

import com.cinema.common.validation.ValidEnum;
import com.cinema.catalog.enums.MovieStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.time.LocalDate;

@Data
public class MovieRequest {
    @NotBlank
    private String title;
    private String description;
    @Positive
    private int durationMinutes;
    private String genre;
    private String director;
    private String movieCast;
    private LocalDate releaseDate;
    private String posterUrl;
    @ValidEnum(enumClass = MovieStatus.class)
    private String status;
}