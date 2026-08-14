package com.cinema.catalog.dto;
import com.cinema.common.validation.ValidEnum;
import com.cinema.catalog.enums.SeatType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import java.util.List;

@Data
public class BulkSeatRequest {
    @NotEmpty
    private List<String> rows;
    @Positive
    private int seatsPerRow;
    @ValidEnum(enumClass = SeatType.class)
    private String seatType;
}