package com.cinema.catalog.dto;
import com.cinema.common.validation.ValidEnum;
import com.cinema.catalog.enums.RoomStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RoomRequest {
    @NotNull
    private Long cinemaId;
    @NotBlank
    private String name;
    @ValidEnum(enumClass = RoomStatus.class)
    private String status;
}