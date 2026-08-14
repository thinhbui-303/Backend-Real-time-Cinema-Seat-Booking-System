package com.cinema.cancellation.repository;
import com.cinema.cancellation.entity.BookingCancellation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingCancellationRepository extends JpaRepository<BookingCancellation, Long> {
}
