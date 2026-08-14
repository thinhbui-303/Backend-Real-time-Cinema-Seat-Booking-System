package com.cinema.sse.dto;

import com.cinema.showtime.enums.ShowtimeSeatStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeatEventMessage {
    private Long showtimeId;
    private List<Long> seatIds;
    private ShowtimeSeatStatus newStatus;
    private Instant timestamp;
}
