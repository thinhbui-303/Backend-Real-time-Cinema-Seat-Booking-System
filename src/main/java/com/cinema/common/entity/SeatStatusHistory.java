package com.cinema.common.entity;

import com.cinema.auth.entity.User;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import jakarta.persistence.*;
import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "seat_status_history")
@Getter
@Setter
public class SeatStatusHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(columnDefinition = "BIGINT UNSIGNED")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "showtime_seat_id", nullable = false, columnDefinition = "BIGINT UNSIGNED")
    private ShowtimeSeat showtimeSeat;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 10)
    private ShowtimeSeatStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 10)
    private ShowtimeSeatStatus toStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", columnDefinition = "BIGINT UNSIGNED")
    private User actorUser;

    @Column(length = 50)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP")
    private Instant createdAt;
}
