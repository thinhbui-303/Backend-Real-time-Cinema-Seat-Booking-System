package com.cinema.booking.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;

@Data
public class BookingResponse {
    private Long id;
    private String publicId;
    private Long userId;
    private Long createdByUserId;
    private Long showtimeId;
    private BigDecimal totalAmount;
    private String status;
    private String idempotencyKey;
    private Instant createdAt;
}
