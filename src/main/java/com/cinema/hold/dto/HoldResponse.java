package com.cinema.hold.dto;

import lombok.Data;
import java.time.Instant;
import java.util.List;

@Data
public class HoldResponse {
    private Long id;
    private Long userId;
    private Long showtimeId;
    private String idempotencyKey;
    private String status;
    private Instant expiresAt;
    private Instant createdAt;
    private Instant updatedAt;
    private List<Long> showtimeSeatIds;
}
