package com.cinema.hold.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class HoldSeatId implements Serializable {
    @Column(name = "hold_id", columnDefinition = "BIGINT UNSIGNED")
    private Long holdId;

    @Column(name = "showtime_seat_id", columnDefinition = "BIGINT UNSIGNED")
    private Long showtimeSeatId;

    public HoldSeatId() {}
    public HoldSeatId(Long holdId, Long showtimeSeatId) {
        this.holdId = holdId;
        this.showtimeSeatId = showtimeSeatId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        HoldSeatId that = (HoldSeatId) o;
        return Objects.equals(holdId, that.holdId) && Objects.equals(showtimeSeatId, that.showtimeSeatId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(holdId, showtimeSeatId);
    }
}
