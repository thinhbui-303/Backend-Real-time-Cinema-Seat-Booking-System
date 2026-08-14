package com.cinema.catalog.service;
import com.cinema.catalog.enums.CinemaStatus;
import com.cinema.catalog.entity.Cinema;
import com.cinema.catalog.repository.CinemaRepository;
import com.cinema.catalog.enums.CinemaStatus;

import com.cinema.catalog.entity.Cinema;
import com.cinema.catalog.repository.CinemaRepository;
import com.cinema.catalog.dto.CinemaRequest;
import com.cinema.catalog.dto.CinemaResponse;
import com.cinema.common.DatabaseExceptionHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CinemaService {
    private final CinemaRepository cinemaRepository;
    private final DatabaseExceptionHandler dbExceptionHandler;

    public CinemaResponse createCinema(CinemaRequest request) {
        return dbExceptionHandler.execute(() -> {
            Cinema cinema = new Cinema();
            BeanUtils.copyProperties(request, cinema);
            if(request.getStatus() == null) cinema.setStatus(CinemaStatus.ACTIVE);
            else cinema.setStatus(CinemaStatus.valueOf(request.getStatus()));
            cinema = cinemaRepository.save(cinema);
            return mapToResponse(cinema);
        });
    }

    public CinemaResponse updateCinema(Long id, CinemaRequest request) {
        return dbExceptionHandler.execute(() -> {
            Cinema cinema = cinemaRepository.findById(id).orElseThrow(() -> new RuntimeException("Cinema not found"));
            BeanUtils.copyProperties(request, cinema);
            if(request.getStatus() != null) cinema.setStatus(CinemaStatus.valueOf(request.getStatus()));
            cinema = cinemaRepository.save(cinema);
            return mapToResponse(cinema);
        });
    }

    public void deleteCinema(Long id) {
        dbExceptionHandler.execute(() -> cinemaRepository.deleteById(id));
    }
    
    public CinemaResponse getCinema(Long id) {
        return mapToResponse(cinemaRepository.findById(id).orElseThrow(() -> new com.cinema.exception.ResourceNotFoundException("Cinema not found")));
    }

    public List<CinemaResponse> getAllCinemas() {
        return cinemaRepository.findAll().stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    private CinemaResponse mapToResponse(Cinema cinema) {
        CinemaResponse res = new CinemaResponse();
        BeanUtils.copyProperties(cinema, res);
        if(cinema.getStatus() != null) res.setStatus(cinema.getStatus().name());
        return res;
    }
}