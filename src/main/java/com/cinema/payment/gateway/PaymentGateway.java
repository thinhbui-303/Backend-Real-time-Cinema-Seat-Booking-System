package com.cinema.payment.gateway;

import java.math.BigDecimal;

public interface PaymentGateway {
    PaymentGatewayResult charge(BigDecimal amount, String method);
}
