package com.cinema.booking.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class BookingStaffRequest {
    @NotNull
    private Long customerUserId;
    
    @NotNull
    private Long showtimeId;
    
    @NotEmpty
    private List<Long> showtimeSeatIds;
    
    @NotBlank
    private String idempotencyKey;
}
