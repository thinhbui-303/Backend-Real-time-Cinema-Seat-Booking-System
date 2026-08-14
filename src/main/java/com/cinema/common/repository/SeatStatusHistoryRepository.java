package com.cinema.common.repository;
import com.cinema.common.entity.SeatStatusHistory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SeatStatusHistoryRepository extends JpaRepository<SeatStatusHistory, Long> {
}
