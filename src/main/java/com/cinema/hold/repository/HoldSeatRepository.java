package com.cinema.hold.repository;
import com.cinema.hold.entity.HoldSeat;
import com.cinema.hold.entity.HoldSeatId;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HoldSeatRepository extends JpaRepository<HoldSeat, HoldSeatId> {
}
