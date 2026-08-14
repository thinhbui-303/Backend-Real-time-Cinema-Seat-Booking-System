package com.cinema.booking.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BookingHistoryResponse {
    private Long id;
    private String publicId;
    private Long showtimeId;
    private String movieTitle;
    private BigDecimal totalAmount;
    private String status;
    private Instant createdAt;
}
