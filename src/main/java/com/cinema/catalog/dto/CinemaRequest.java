package com.cinema.catalog.dto;
import com.cinema.common.validation.ValidEnum;
import com.cinema.catalog.enums.CinemaStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CinemaRequest {
    @NotBlank
    private String name;
    @NotBlank
    private String address;
    private String description;
    @ValidEnum(enumClass = CinemaStatus.class)
    private String status;
}