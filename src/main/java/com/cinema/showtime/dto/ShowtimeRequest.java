package com.cinema.showtime.dto;

import com.cinema.common.validation.ValidEnum;
import com.cinema.showtime.enums.ShowtimeStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ShowtimeRequest {
    @NotNull
    private Long movieId;
    @NotNull
    private Long roomId;
    @NotNull
    private LocalDateTime startTime;
    @NotNull
    private LocalDateTime endTime;
    @NotNull
    @Min(0)
    private BigDecimal basePrice;
    
    @ValidEnum(enumClass = ShowtimeStatus.class)
    private String status;
}
