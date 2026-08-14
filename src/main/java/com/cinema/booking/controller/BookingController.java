package com.cinema.booking.controller;
import com.cinema.booking.entity.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import com.cinema.booking.dto.BookingHistoryResponse;
import com.cinema.booking.dto.BookingDetailResponse;

import com.cinema.booking.dto.BookingHoldRequest;
import com.cinema.booking.dto.BookingResponse;
import com.cinema.booking.dto.BookingStaffRequest;
import com.cinema.booking.service.BookingService;
import com.cinema.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping("/bookings/hold")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createBookingFromHold(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @Valid @RequestBody BookingHoldRequest request) {
        return bookingService.createBookingFromHold(
                userPrincipal.getId(), 
                userPrincipal.getId(), 
                request.getHoldId(), 
                request.getIdempotencyKey());
    }

    @PostMapping("/staff/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createBookingByStaff(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @Valid @RequestBody BookingStaffRequest request) {
        return bookingService.createBookingByStaff(userPrincipal.getId(), request);
    }
    @GetMapping("/bookings")
    public Page<BookingHistoryResponse> getBookingHistory(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return bookingService.getBookingHistory(userPrincipal.getId(), pageable);
    }

    @GetMapping("/bookings/{id}")
    public BookingDetailResponse getBookingDetail(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable Long id) {
        return bookingService.getBookingDetail(id, userPrincipal.getId());
    }

    @DeleteMapping("/bookings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelBooking(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable Long id) {
        bookingService.cancelBooking(id, userPrincipal.getId());
    }
}