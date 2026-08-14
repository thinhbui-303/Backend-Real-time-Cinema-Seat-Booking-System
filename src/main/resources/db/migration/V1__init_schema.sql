-- =====================================================================
-- Real-time Cinema Booking System
-- Database Schema v2
-- MySQL 8.0.16+
-- InnoDB
--
-- Main improvements:
-- 1. showtimes no longer stores cinema_id.
--    showtime -> room -> cinema
-- 2. showtime_seats is the single source of truth for seat status.
-- 3. Hold information is normalized into:
--       holds -> hold_seats -> showtime_seats
-- 4. Keep version for optimistic locking.
-- 5. Keep idempotency keys for Hold / Booking / Payment.
-- 6. Keep price_at_booking for historical price consistency.
-- 7. Keep seat_status_history for auditability.
-- =====================================================================

SET default_storage_engine = InnoDB;
SET NAMES utf8mb4;


-- =====================================================================
-- 1. ROLES
-- =====================================================================

CREATE TABLE roles (
    id              SMALLINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    code            VARCHAR(20) NOT NULL UNIQUE,
    description     VARCHAR(100)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


INSERT INTO roles (code, description) VALUES
    ('CUSTOMER', 'End user who books tickets'),
    ('STAFF',    'Cinema counter staff'),
    ('ADMIN',    'System administrator');


-- =====================================================================
-- 2. USERS
-- =====================================================================

CREATE TABLE users (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    public_id       CHAR(36) NOT NULL DEFAULT (UUID()) UNIQUE,

    email           VARCHAR(255)
                    COLLATE utf8mb4_0900_ai_ci
                    NOT NULL,

    password_hash   VARCHAR(100) NOT NULL,

    full_name       VARCHAR(150) NOT NULL,

    phone_number    VARCHAR(20),

    role_id         SMALLINT UNSIGNED NOT NULL,

    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (
                        status IN (
                            'ACTIVE',
                            'INACTIVE',
                            'BANNED'
                        )
                    ),

    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at      TIMESTAMP NOT NULL
                    DEFAULT CURRENT_TIMESTAMP
                    ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uq_users_email
        UNIQUE (email),

    CONSTRAINT fk_users_role
        FOREIGN KEY (role_id)
        REFERENCES roles(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_users_role
    ON users(role_id);


-- =====================================================================
-- 3. MOVIES
-- =====================================================================

CREATE TABLE movies (
    id                  BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    title               VARCHAR(255) NOT NULL,

    description         TEXT,

    duration_minutes    SMALLINT UNSIGNED NOT NULL,

    genre               VARCHAR(100),

    director            VARCHAR(150),

    movie_cast         TEXT,

    release_date        DATE,

    poster_url          TEXT,

    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (
                            status IN (
                                'ACTIVE',
                                'INACTIVE',
                                'COMING_SOON',
                                'ARCHIVED'
                            )
                        ),

    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at          TIMESTAMP NOT NULL
                        DEFAULT CURRENT_TIMESTAMP
                        ON UPDATE CURRENT_TIMESTAMP,

    CHECK (duration_minutes > 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_movies_status
    ON movies(status);


CREATE FULLTEXT INDEX ft_movies_title
    ON movies(title);


-- =====================================================================
-- 4. CINEMAS
-- =====================================================================

CREATE TABLE cinemas (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    name            VARCHAR(150) NOT NULL,

    address         VARCHAR(255) NOT NULL,

    description     TEXT,

    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (
                        status IN (
                            'ACTIVE',
                            'INACTIVE'
                        )
                    ),

    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at      TIMESTAMP NOT NULL
                    DEFAULT CURRENT_TIMESTAMP
                    ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_cinemas_status
    ON cinemas(status);


-- =====================================================================
-- 5. ROOMS
-- =====================================================================

CREATE TABLE rooms (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    cinema_id       BIGINT UNSIGNED NOT NULL,

    name            VARCHAR(100) NOT NULL,

    /*
     * Denormalized counter.
     * Kept in sync by database triggers.
     */
    total_seats     SMALLINT UNSIGNED NOT NULL DEFAULT 0,

    status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                    CHECK (
                        status IN (
                            'ACTIVE',
                            'INACTIVE',
                            'MAINTENANCE'
                        )
                    ),

    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at      TIMESTAMP NOT NULL
                    DEFAULT CURRENT_TIMESTAMP
                    ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uq_room_cinema_name
        UNIQUE (cinema_id, name),

    CONSTRAINT fk_rooms_cinema
        FOREIGN KEY (cinema_id)
        REFERENCES cinemas(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_rooms_cinema
    ON rooms(cinema_id);


-- =====================================================================
-- 6. PHYSICAL SEATS
-- =====================================================================

CREATE TABLE seats (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    room_id         BIGINT UNSIGNED NOT NULL,

    seat_row        VARCHAR(5) NOT NULL,

    seat_number     SMALLINT UNSIGNED NOT NULL,

    seat_code       VARCHAR(10) NOT NULL,

    seat_type       VARCHAR(20) NOT NULL DEFAULT 'STANDARD'
                    CHECK (
                        seat_type IN (
                            'STANDARD',
                            'VIP',
                            'COUPLE'
                        )
                    ),

    is_active       TINYINT(1) NOT NULL DEFAULT 1,

    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at      TIMESTAMP NOT NULL
                    DEFAULT CURRENT_TIMESTAMP
                    ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT uq_seat_room_code
        UNIQUE (room_id, seat_code),

    CONSTRAINT fk_seats_room
        FOREIGN KEY (room_id)
        REFERENCES rooms(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_seats_room
    ON seats(room_id);


-- =====================================================================
-- 7. ROOM SEAT COUNTER
-- =====================================================================

DELIMITER $$

CREATE TRIGGER trg_seats_after_insert
AFTER INSERT ON seats
FOR EACH ROW
BEGIN

    UPDATE rooms
    SET total_seats = total_seats + 1
    WHERE id = NEW.room_id;

END$$


CREATE TRIGGER trg_seats_after_delete
AFTER DELETE ON seats
FOR EACH ROW
BEGIN

    UPDATE rooms
    SET total_seats = total_seats - 1
    WHERE id = OLD.room_id;

END$$

DELIMITER ;


-- =====================================================================
-- 8. SHOWTIMES
--
-- IMPORTANT:
-- No cinema_id here.
--
-- Relationship:
--
-- showtimes
--     ↓
-- room_id
--     ↓
-- rooms
--     ↓
-- cinema_id
--     ↓
-- cinemas
-- =====================================================================

CREATE TABLE showtimes (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    movie_id        BIGINT UNSIGNED NOT NULL,

    room_id         BIGINT UNSIGNED NOT NULL,

    /*
     * Application stores UTC.
     * DATETIME has no timezone information.
     */
    start_time      DATETIME NOT NULL,

    end_time        DATETIME NOT NULL,

    base_price      DECIMAL(12,2) NOT NULL DEFAULT 0,

    status          VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED'
                    CHECK (
                        status IN (
                            'SCHEDULED',
                            'ONGOING',
                            'ENDED',
                            'CANCELLED'
                        )
                    ),

    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at      TIMESTAMP NOT NULL
                    DEFAULT CURRENT_TIMESTAMP
                    ON UPDATE CURRENT_TIMESTAMP,

    CHECK (end_time > start_time),

    CHECK (base_price >= 0),

    CONSTRAINT fk_showtimes_movie
        FOREIGN KEY (movie_id)
        REFERENCES movies(id),

    CONSTRAINT fk_showtimes_room
        FOREIGN KEY (room_id)
        REFERENCES rooms(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_showtimes_movie
    ON showtimes(movie_id);


CREATE INDEX idx_showtimes_room_time
    ON showtimes(room_id, start_time);


CREATE INDEX idx_showtimes_room_status_time
    ON showtimes(room_id, status, start_time);


-- =====================================================================
-- 9. PREVENT OVERLAPPING SHOWTIMES IN SAME ROOM
--
-- MySQL does not provide PostgreSQL-style EXCLUDE constraint.
-- Therefore the application/database trigger checks overlapping
-- showtimes.
-- =====================================================================

DELIMITER $$

CREATE TRIGGER trg_showtimes_no_overlap_ins
BEFORE INSERT ON showtimes
FOR EACH ROW
BEGIN

    IF NEW.status <> 'CANCELLED'
       AND EXISTS (
            SELECT 1
            FROM showtimes
            WHERE room_id = NEW.room_id
              AND status <> 'CANCELLED'
              AND start_time < NEW.end_time
              AND end_time > NEW.start_time
       )
    THEN

        SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT =
            'Showtime overlaps an existing showtime in this room';

    END IF;

END$$


CREATE TRIGGER trg_showtimes_no_overlap_upd
BEFORE UPDATE ON showtimes
FOR EACH ROW
BEGIN

    IF NEW.status <> 'CANCELLED'
       AND EXISTS (
            SELECT 1
            FROM showtimes
            WHERE room_id = NEW.room_id
              AND id <> NEW.id
              AND status <> 'CANCELLED'
              AND start_time < NEW.end_time
              AND end_time > NEW.start_time
       )
    THEN

        SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT =
            'Showtime overlaps an existing showtime in this room';

    END IF;

END$$

DELIMITER ;


-- =====================================================================
-- 10. SHOWTIME SEATS
--
-- This is the SINGLE SOURCE OF TRUTH for seat state.
--
-- AVAILABLE
-- HELD
-- BOOKED
--
-- Every showtime gets its own rows.
--
-- Example:
--
-- Seat A1
--
-- Showtime 19:00 -> AVAILABLE
-- Showtime 22:00 -> BOOKED
--
-- Same physical seat, different showtime state.
-- =====================================================================

CREATE TABLE showtime_seats (
    id                  BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    showtime_id         BIGINT UNSIGNED NOT NULL,

    seat_id             BIGINT UNSIGNED NOT NULL,

    price               DECIMAL(12,2) NOT NULL,

    status              VARCHAR(10) NOT NULL DEFAULT 'AVAILABLE'
                        CHECK (
                            status IN (
                                'AVAILABLE',
                                'HELD',
                                'BOOKED'
                            )
                        ),

    /*
     * Optimistic locking support.
     *
     * Actual booking/hold flow should still use
     * SELECT ... FOR UPDATE inside a transaction.
     */
    version             INT UNSIGNED NOT NULL DEFAULT 0,

    updated_at          TIMESTAMP NOT NULL
                        DEFAULT CURRENT_TIMESTAMP
                        ON UPDATE CURRENT_TIMESTAMP,

    UNIQUE KEY uq_showtime_seat
        (showtime_id, seat_id),

    CONSTRAINT fk_ss_showtime
        FOREIGN KEY (showtime_id)
        REFERENCES showtimes(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_ss_seat
        FOREIGN KEY (seat_id)
        REFERENCES seats(id),

    CHECK (price >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


-- Seat map:
-- WHERE showtime_id = ?
CREATE INDEX idx_showtime_seats_map
    ON showtime_seats(showtime_id, status);


-- Direct lookup:
-- WHERE showtime_id = ? AND seat_id = ?
CREATE INDEX idx_showtime_seats_seat
    ON showtime_seats(showtime_id, seat_id);


-- =====================================================================
-- 11. HOLDS
--
-- One Hold can contain multiple seats.
--
-- holds
--    ↓
-- hold_seats
--    ↓
-- showtime_seats
--
-- This supports atomic multi-seat hold.
-- =====================================================================

CREATE TABLE holds (
    id                  BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    user_id             BIGINT UNSIGNED NOT NULL,

    showtime_id         BIGINT UNSIGNED NOT NULL,

    idempotency_key     VARCHAR(100) NOT NULL,

    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                        CHECK (
                            status IN (
                                'ACTIVE',
                                'RELEASED',
                                'EXPIRED',
                                'CONSUMED'
                            )
                        ),

    expires_at          TIMESTAMP NOT NULL,

    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at          TIMESTAMP NOT NULL
                        DEFAULT CURRENT_TIMESTAMP
                        ON UPDATE CURRENT_TIMESTAMP,

    UNIQUE KEY uq_holds_user_idempotency
        (user_id, idempotency_key),

    CONSTRAINT fk_holds_user
        FOREIGN KEY (user_id)
        REFERENCES users(id),

    CONSTRAINT fk_holds_showtime
        FOREIGN KEY (showtime_id)
        REFERENCES showtimes(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_holds_user_status
    ON holds(user_id, status);


CREATE INDEX idx_holds_showtime_status
    ON holds(showtime_id, status);


CREATE INDEX idx_holds_expiration
    ON holds(status, expires_at);


-- =====================================================================
-- 12. HOLD SEATS
--
-- Junction table for multi-seat hold.
-- =====================================================================

CREATE TABLE hold_seats (
    hold_id             BIGINT UNSIGNED NOT NULL,

    showtime_seat_id    BIGINT UNSIGNED NOT NULL,

    PRIMARY KEY (
        hold_id,
        showtime_seat_id
    ),

    CONSTRAINT fk_hold_seats_hold
        FOREIGN KEY (hold_id)
        REFERENCES holds(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_hold_seats_showtime_seat
        FOREIGN KEY (showtime_seat_id)
        REFERENCES showtime_seats(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_hold_seats_showtime_seat
    ON hold_seats(showtime_seat_id);


-- =====================================================================
-- 13. BOOKINGS
-- =====================================================================

CREATE TABLE bookings (
    id                  BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    /*
     * Internal ID = database relation.
     * public_id = exposed to API / QR / ticket.
     */
    public_id           CHAR(36)
                        NOT NULL
                        DEFAULT (UUID())
                        UNIQUE,

    /*
     * Customer who owns the booking.
     */
    user_id             BIGINT UNSIGNED NOT NULL,

    /*
     * User who created the booking.
     * For online booking: customer.
     * For counter booking: staff/admin.
     */
    created_by_user_id  BIGINT UNSIGNED NOT NULL,

    showtime_id         BIGINT UNSIGNED NOT NULL,

    total_amount        DECIMAL(12,2) NOT NULL,

    status              VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                        CHECK (
                            status IN (
                                'PENDING',
                                'PAID',
                                'FAILED',
                                'CANCELLED'
                            )
                        ),

    idempotency_key     VARCHAR(100) NOT NULL,

    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at          TIMESTAMP NOT NULL
                        DEFAULT CURRENT_TIMESTAMP
                        ON UPDATE CURRENT_TIMESTAMP,

    CHECK (total_amount >= 0),

    UNIQUE KEY uq_bookings_user_idempotency
        (user_id, idempotency_key),

    CONSTRAINT fk_bookings_user
        FOREIGN KEY (user_id)
        REFERENCES users(id),

    CONSTRAINT fk_bookings_creator
        FOREIGN KEY (created_by_user_id)
        REFERENCES users(id),

    CONSTRAINT fk_bookings_showtime
        FOREIGN KEY (showtime_id)
        REFERENCES showtimes(id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_bookings_user_created
    ON bookings(user_id, created_at DESC);


CREATE INDEX idx_bookings_showtime
    ON bookings(showtime_id);


CREATE INDEX idx_bookings_status
    ON bookings(status);


-- =====================================================================
-- 14. BOOKING SEATS
--
-- Stores exactly which seats belong to a booking.
--
-- price_at_booking is important:
-- future price changes must not modify historical bookings.
-- =====================================================================

CREATE TABLE booking_seats (
    booking_id          BIGINT UNSIGNED NOT NULL,

    showtime_seat_id    BIGINT UNSIGNED NOT NULL,

    price_at_booking    DECIMAL(12,2) NOT NULL,

    PRIMARY KEY (
        booking_id,
        showtime_seat_id
    ),

    CONSTRAINT fk_booking_seats_booking
        FOREIGN KEY (booking_id)
        REFERENCES bookings(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_booking_seats_showtime_seat
        FOREIGN KEY (showtime_seat_id)
        REFERENCES showtime_seats(id),

    CHECK (price_at_booking >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_booking_seats_showtime_seat
    ON booking_seats(showtime_seat_id);


-- =====================================================================
-- 15. PAYMENTS
-- =====================================================================

CREATE TABLE payments (
    id                      BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    booking_id              BIGINT UNSIGNED NOT NULL,

    idempotency_key         VARCHAR(100) NOT NULL UNIQUE,

    amount                  DECIMAL(12,2) NOT NULL,

    currency                CHAR(3) NOT NULL DEFAULT 'VND',

    method                  VARCHAR(30) NOT NULL,

    status                  VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                            CHECK (
                                status IN (
                                    'PENDING',
                                    'SUCCESS',
                                    'FAILED',
                                    'TIMEOUT'
                                )
                            ),

    gateway_transaction_id  VARCHAR(100),

    gateway_response        JSON,

    created_at              TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    updated_at              TIMESTAMP NOT NULL
                            DEFAULT CURRENT_TIMESTAMP
                            ON UPDATE CURRENT_TIMESTAMP,

    CONSTRAINT fk_payments_booking
        FOREIGN KEY (booking_id)
        REFERENCES bookings(id),

    CHECK (amount >= 0)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_payments_booking
    ON payments(booking_id);


CREATE INDEX idx_payments_gateway_transaction
    ON payments(gateway_transaction_id);


-- =====================================================================
-- 16. BOOKING CANCELLATIONS
--
-- BR-012 is not fully defined yet.
-- Therefore this table intentionally remains flexible.
-- =====================================================================

CREATE TABLE booking_cancellations (
    id                  BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    booking_id          BIGINT UNSIGNED NOT NULL,

    cancelled_by_user_id BIGINT UNSIGNED NOT NULL,

    reason              TEXT,

    refund_status       VARCHAR(20) NOT NULL DEFAULT 'NOT_APPLICABLE'
                        CHECK (
                            refund_status IN (
                                'NOT_APPLICABLE',
                                'PENDING',
                                'COMPLETED',
                                'REJECTED'
                            )
                        ),

    refund_amount       DECIMAL(12,2),

    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_cancellations_booking
        FOREIGN KEY (booking_id)
        REFERENCES bookings(id),

    CONSTRAINT fk_cancellations_user
        FOREIGN KEY (cancelled_by_user_id)
        REFERENCES users(id),

    CHECK (
        refund_amount IS NULL
        OR refund_amount >= 0
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_cancellations_booking
    ON booking_cancellations(booking_id);


-- =====================================================================
-- 17. SEAT STATUS HISTORY
--
-- Audit trail for important state transitions.
--
-- AVAILABLE -> HELD
-- HELD      -> AVAILABLE
-- HELD      -> BOOKED
-- BOOKED    -> CANCELLED / AVAILABLE (depending on business rule)
-- =====================================================================

CREATE TABLE seat_status_history (
    id                  BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,

    showtime_seat_id    BIGINT UNSIGNED NOT NULL,

    from_status         VARCHAR(10),

    to_status           VARCHAR(10) NOT NULL,

    actor_user_id       BIGINT UNSIGNED,

    reason              VARCHAR(50),

    created_at          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_seat_history_seat
        FOREIGN KEY (showtime_seat_id)
        REFERENCES showtime_seats(id),

    CONSTRAINT fk_seat_history_user
        FOREIGN KEY (actor_user_id)
        REFERENCES users(id),

    CHECK (
        from_status IS NULL
        OR from_status IN (
            'AVAILABLE',
            'HELD',
            'BOOKED'
        )
    ),

    CHECK (
        to_status IN (
            'AVAILABLE',
            'HELD',
            'BOOKED'
        )
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE INDEX idx_seat_history_seat_time
    ON seat_status_history(
        showtime_seat_id,
        created_at
    );


-- =====================================================================
-- END OF DATABASE SCHEMA
-- =====================================================================