package com.cinema.hold.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;

@Data
public class HoldRequest {
    @NotNull
    private Long showtimeId;
    
    @NotEmpty
    private List<Long> showtimeSeatIds;

    @NotNull
    private String idempotencyKey;
}
