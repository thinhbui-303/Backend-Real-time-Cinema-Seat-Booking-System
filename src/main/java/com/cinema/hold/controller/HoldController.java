package com.cinema.hold.controller;
import com.cinema.hold.entity.Hold;

import com.cinema.hold.dto.HoldRequest;
import com.cinema.hold.dto.HoldResponse;
import com.cinema.hold.service.HoldService;
import com.cinema.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/holds")
@RequiredArgsConstructor
public class HoldController {

    private final HoldService holdService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HoldResponse createHold(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @Valid @RequestBody HoldRequest request) {
        return holdService.createHold(userPrincipal.getId(), request);
    }

    @DeleteMapping("/{id}")
    public HoldResponse releaseHold(
            @AuthenticationPrincipal UserPrincipal userPrincipal,
            @PathVariable Long id) {
        return holdService.releaseHold(userPrincipal.getId(), id);
    }
}
