package com.cinema.payment.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.time.Instant;

@Data
public class PaymentResponse {
    private Long id;
    private Long bookingId;
    private String idempotencyKey;
    private BigDecimal amount;
    private String currency;
    private String method;
    private String status;
    private String gatewayTransactionId;
    private Instant createdAt;
    private Instant updatedAt;
}
