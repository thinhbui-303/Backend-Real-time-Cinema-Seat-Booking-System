package com.cinema.hold.entity;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.entity.HoldSeatId;

import com.cinema.showtime.entity.ShowtimeSeat;
import jakarta.persistence.*;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "hold_seats")
public class HoldSeat {
    @EmbeddedId
    private HoldSeatId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("holdId")
    @JoinColumn(name = "hold_id", columnDefinition = "BIGINT UNSIGNED")
    private Hold hold;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("showtimeSeatId")
    @JoinColumn(name = "showtime_seat_id", columnDefinition = "BIGINT UNSIGNED")
    private ShowtimeSeat showtimeSeat;
}
