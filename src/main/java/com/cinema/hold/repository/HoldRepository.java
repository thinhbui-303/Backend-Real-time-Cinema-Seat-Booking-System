package com.cinema.hold.repository;
import com.cinema.hold.entity.Hold;
import com.cinema.hold.enums.HoldStatus;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

@Repository
public interface HoldRepository extends JpaRepository<Hold, Long> {
    Optional<Hold> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);
    long countByUserIdAndShowtimeIdAndStatus(Long userId, Long showtimeId, HoldStatus status);

    boolean existsByShowtimeIdAndStatus(Long showtimeId, HoldStatus status);

    @Query("SELECT h.id FROM Hold h WHERE h.status IN ('ACTIVE', 'CONSUMED') AND h.expiresAt < :now ORDER BY h.expiresAt ASC")
    List<Long> findExpiredActiveIds(@Param("now") Instant now, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Hold h WHERE h.id = :id")
    Optional<Hold> findByIdForUpdate(@Param("id") Long id);
    @Query("SELECT hs.id.showtimeSeatId FROM HoldSeat hs WHERE hs.id.holdId = :holdId")
    List<Long> findSeatIdsByHoldId(@Param("holdId") Long holdId);
}
