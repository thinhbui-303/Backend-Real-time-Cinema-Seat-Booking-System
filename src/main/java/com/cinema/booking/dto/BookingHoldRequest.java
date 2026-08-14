package com.cinema.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class BookingHoldRequest {
    @NotNull
    private Long holdId;
    
    @NotBlank
    private String idempotencyKey;
}
