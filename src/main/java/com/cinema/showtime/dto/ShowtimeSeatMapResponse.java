package com.cinema.showtime.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class ShowtimeSeatMapResponse {
    private Long id;
    private String seatCode;
    private String seatType;
    private BigDecimal price;
    private String status;
}
