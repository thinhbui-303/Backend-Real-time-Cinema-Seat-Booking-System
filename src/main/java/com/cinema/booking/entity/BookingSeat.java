package com.cinema.booking.entity;
import com.cinema.booking.entity.Booking;
import com.cinema.booking.entity.BookingSeatId;

import com.cinema.showtime.entity.ShowtimeSeat;
import jakarta.persistence.*;
import java.math.BigDecimal;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Entity
@Table(name = "booking_seats")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class BookingSeat {
    @EmbeddedId
    private BookingSeatId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("bookingId")
    @JoinColumn(name = "booking_id", columnDefinition = "BIGINT UNSIGNED")
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("showtimeSeatId")
    @JoinColumn(name = "showtime_seat_id", columnDefinition = "BIGINT UNSIGNED")
    private ShowtimeSeat showtimeSeat;

    @Column(name = "price_at_booking", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceAtBooking;
}
