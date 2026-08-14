package com.cinema.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Embeddable
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BookingSeatId implements Serializable {
    @Column(name = "booking_id", columnDefinition = "BIGINT UNSIGNED")
    private Long bookingId;

    @Column(name = "showtime_seat_id", columnDefinition = "BIGINT UNSIGNED")
    private Long showtimeSeatId;

}
