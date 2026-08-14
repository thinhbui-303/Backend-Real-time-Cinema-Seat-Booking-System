package com.cinema.catalog.dto;
import com.cinema.common.validation.ValidEnum;
import com.cinema.catalog.enums.SeatType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class SeatRequest {
    @NotNull
    private Long roomId;
    @NotBlank
    private String seatRow;
    @Positive
    private Short seatNumber;
    @NotBlank
    private String seatCode;
    @ValidEnum(enumClass = SeatType.class)
    private String seatType;
    private Boolean isActive = true;
}