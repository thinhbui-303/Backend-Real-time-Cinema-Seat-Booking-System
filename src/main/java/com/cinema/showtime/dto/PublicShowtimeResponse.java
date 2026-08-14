package com.cinema.showtime.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class PublicShowtimeResponse {
    private Long id;
    
    private Long movieId;
    private String movieTitle;
    
    private Long cinemaId;
    private String cinemaName;
    
    private Long roomId;
    private String roomName;
    
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private BigDecimal basePrice;
    private String status;
}
