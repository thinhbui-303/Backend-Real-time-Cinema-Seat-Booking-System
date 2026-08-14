package com.cinema.payment.controller;
import com.cinema.payment.entity.Payment;

import com.cinema.payment.dto.PaymentRequest;
import com.cinema.payment.dto.PaymentResponse;
import com.cinema.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/customer/payments")
public class PaymentController {
    
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<PaymentResponse> processPayment(@Valid @RequestBody PaymentRequest request) {
        PaymentResponse response = paymentService.processPayment(
                request.getBookingId(),
                request.getIdempotencyKey(),
                request.getMethod()
        );
        return ResponseEntity.ok(response);
    }
}
