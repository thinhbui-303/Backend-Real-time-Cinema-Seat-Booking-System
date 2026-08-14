package com.cinema.showtime.service;
import com.cinema.booking.enums.BookingStatus;
import com.cinema.booking.repository.BookingRepository;
import com.cinema.hold.enums.HoldStatus;
import com.cinema.hold.repository.HoldRepository;
import com.cinema.showtime.entity.Showtime;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.repository.ShowtimeRepository;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import com.cinema.showtime.enums.ShowtimeStatus;
import com.cinema.showtime.enums.ShowtimeSeatStatus;

import com.cinema.catalog.entity.Movie;
import com.cinema.catalog.entity.Room;
import com.cinema.catalog.entity.Seat;
import com.cinema.catalog.enums.SeatType;
import com.cinema.catalog.repository.MovieRepository;
import com.cinema.catalog.repository.RoomRepository;
import com.cinema.catalog.repository.SeatRepository;
import com.cinema.common.DatabaseExceptionHandler;
import com.cinema.exception.BadRequestException;
import com.cinema.exception.ResourceNotFoundException;
import com.cinema.showtime.entity.Showtime;
import com.cinema.showtime.entity.ShowtimeSeat;
import com.cinema.showtime.enums.ShowtimeSeatStatus;
import com.cinema.showtime.enums.ShowtimeStatus;
import com.cinema.showtime.dto.ShowtimeRequest;
import com.cinema.showtime.dto.ShowtimeResponse;
import com.cinema.showtime.dto.ShowtimeSeatMapResponse;
import com.cinema.showtime.dto.PublicShowtimeResponse;
import com.cinema.showtime.repository.ShowtimeRepository;
import com.cinema.showtime.repository.ShowtimeSeatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShowtimeService {
    private final ShowtimeRepository showtimeRepository;
    private final ShowtimeSeatRepository showtimeSeatRepository;
    private final MovieRepository movieRepository;
    private final RoomRepository roomRepository;
    private final SeatRepository seatRepository;
    private final BookingRepository bookingRepository;
    private final HoldRepository holdRepository;
    private final DatabaseExceptionHandler dbExceptionHandler;

    @Transactional
    public ShowtimeResponse createShowtime(ShowtimeRequest request) {
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BadRequestException("Validation error: endTime must be strictly greater than startTime");
        }

        Movie movie = movieRepository.findById(request.getMovieId())
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found"));

        Room room = roomRepository.findByIdForUpdate(request.getRoomId())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));

        return dbExceptionHandler.execute(() -> {
            Showtime showtime = new Showtime();
            showtime.setMovie(movie);
            showtime.setRoom(room);
            showtime.setStartTime(request.getStartTime());
            showtime.setEndTime(request.getEndTime());
            showtime.setBasePrice(request.getBasePrice());
            if (request.getStatus() != null) {
                showtime.setStatus(ShowtimeStatus.valueOf(request.getStatus()));
            }

            Showtime savedShowtime = showtimeRepository.save(showtime);

            List<Seat> seats = seatRepository.findByRoomId(room.getId());
            List<ShowtimeSeat> showtimeSeats = new ArrayList<>();

            for (Seat seat : seats) {
                ShowtimeSeat ss = new ShowtimeSeat();
                ss.setShowtime(savedShowtime);
                ss.setSeat(seat);
                ss.setStatus(ShowtimeSeatStatus.AVAILABLE);
                
                BigDecimal surcharge = BigDecimal.ZERO;
                if (seat.getSeatType() == SeatType.VIP) {
                    surcharge = new BigDecimal("20.00");
                } else if (seat.getSeatType() == SeatType.COUPLE) {
                    surcharge = new BigDecimal("50.00");
                }
                ss.setPrice(request.getBasePrice().add(surcharge));
                showtimeSeats.add(ss);
            }
            
            showtimeSeatRepository.saveAll(showtimeSeats);
            
            ShowtimeResponse res = new ShowtimeResponse();
            BeanUtils.copyProperties(savedShowtime, res);
            res.setMovieId(movie.getId());
            res.setRoomId(room.getId());
            if (savedShowtime.getStatus() != null) {
                res.setStatus(savedShowtime.getStatus().name());
            }
            return res;
        });
    }

    @Transactional(readOnly = true)
    public List<ShowtimeSeatMapResponse> getSeatMap(Long showtimeId) {
        List<ShowtimeSeat> seats = showtimeSeatRepository.findByShowtimeIdOrderBySeat(showtimeId);
        return seats.stream().map(ss -> {
            ShowtimeSeatMapResponse res = new ShowtimeSeatMapResponse();
            res.setId(ss.getId());
            res.setSeatCode(ss.getSeat().getSeatCode());
            res.setSeatType(ss.getSeat().getSeatType().name());
            res.setPrice(ss.getPrice());
            res.setStatus(ss.getStatus().name());
            return res;
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<PublicShowtimeResponse> getPublicShowtimes(Long movieId, Long cinemaId, java.time.LocalDate date) {
        // Parse date as UTC calendar day boundary
        java.time.LocalDateTime startDate = null;
        java.time.LocalDateTime endDate = null;
        if (date != null) {
            startDate = date.atStartOfDay();
            endDate = date.atTime(23, 59, 59);
        }

        // Showtime -> Room -> Cinema relationship is resolved in the repository query
        List<Showtime> showtimes = showtimeRepository.findShowtimesByFilters(movieId, cinemaId, startDate, endDate);
        
        return showtimes.stream().map(s -> {
            PublicShowtimeResponse res = new PublicShowtimeResponse();
            res.setId(s.getId());
            res.setMovieId(s.getMovie().getId());
            res.setMovieTitle(s.getMovie().getTitle());
            res.setCinemaId(s.getRoom().getCinema().getId());
            res.setCinemaName(s.getRoom().getCinema().getName());
            res.setRoomId(s.getRoom().getId());
            res.setRoomName(s.getRoom().getName());
            res.setStartTime(s.getStartTime());
            res.setEndTime(s.getEndTime());
            res.setBasePrice(s.getBasePrice());
            if (s.getStatus() != null) {
                res.setStatus(s.getStatus().name());
            }
            return res;
        }).collect(Collectors.toList());
    }

    @Transactional
    public ShowtimeResponse updateShowtime(Long id, ShowtimeRequest request) {
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BadRequestException("Validation error: endTime must be strictly greater than startTime");
        }

        return dbExceptionHandler.execute(() -> {
            Showtime showtime = showtimeRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Showtime not found"));

            // 1. Lock all seats for this showtime to prevent concurrent hold/booking creation
            List<ShowtimeSeat> seats = showtimeSeatRepository.findByShowtimeIdForUpdate(id);

            // 2. Check for active holds or active bookings
            boolean hasActiveHolds = holdRepository.existsByShowtimeIdAndStatus(id, HoldStatus.ACTIVE);
            boolean hasBookings = bookingRepository.existsByShowtimeIdAndStatusIn(id, 
                    List.of(BookingStatus.PENDING, BookingStatus.PAID));

            if (hasBookings || hasActiveHolds) {
                throw new com.cinema.exception.ConflictException("Cannot modify showtime because it has active holds or bookings");
            }

            Movie movie = movieRepository.findById(request.getMovieId())
                    .orElseThrow(() -> new ResourceNotFoundException("Movie not found"));

            Room room = roomRepository.findByIdForUpdate(request.getRoomId())
                    .orElseThrow(() -> new ResourceNotFoundException("Room not found"));

            // If room changed, we must drop old seats and recreate. To keep it simple and safe:
            if (!showtime.getRoom().getId().equals(room.getId())) {
                throw new com.cinema.exception.ConflictException("Changing room is not supported for existing showtimes. Please cancel and create a new one.");
            }

            showtime.setMovie(movie);
            showtime.setStartTime(request.getStartTime());
            showtime.setEndTime(request.getEndTime());
            showtime.setBasePrice(request.getBasePrice());
            if (request.getStatus() != null) {
                showtime.setStatus(ShowtimeStatus.valueOf(request.getStatus()));
            }

            // Update prices of seats
            for (ShowtimeSeat ss : seats) {
                BigDecimal surcharge = BigDecimal.ZERO;
                if (ss.getSeat().getSeatType() == SeatType.VIP) {
                    surcharge = new BigDecimal("20.00");
                } else if (ss.getSeat().getSeatType() == SeatType.COUPLE) {
                    surcharge = new BigDecimal("50.00");
                }
                ss.setPrice(request.getBasePrice().add(surcharge));
            }
            showtimeSeatRepository.saveAll(seats);

            Showtime savedShowtime = showtimeRepository.save(showtime);
            
            ShowtimeResponse res = new ShowtimeResponse();
            BeanUtils.copyProperties(savedShowtime, res);
            res.setMovieId(movie.getId());
            res.setRoomId(room.getId());
            if (savedShowtime.getStatus() != null) {
                res.setStatus(savedShowtime.getStatus().name());
            }
            return res;
        });
    }

    @Transactional
    public void deleteShowtime(Long id) {
        dbExceptionHandler.execute(() -> {
            Showtime showtime = showtimeRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Showtime not found"));

            // 1. Lock all seats for this showtime to prevent concurrent hold/booking creation
            List<ShowtimeSeat> seats = showtimeSeatRepository.findByShowtimeIdForUpdate(id);

            // 2. Check for active holds or active bookings
            boolean hasActiveHolds = holdRepository.existsByShowtimeIdAndStatus(id, HoldStatus.ACTIVE);
            boolean hasBookings = bookingRepository.existsByShowtimeIdAndStatusIn(id, 
                    List.of(BookingStatus.PENDING, BookingStatus.PAID));

            if (hasBookings || hasActiveHolds) {
                throw new com.cinema.exception.ConflictException("Cannot delete showtime because it has active holds or bookings");
            }

            // Soft delete
            showtime.setStatus(ShowtimeStatus.CANCELLED);
            showtimeRepository.save(showtime);
            return null;
        });
    }
}
