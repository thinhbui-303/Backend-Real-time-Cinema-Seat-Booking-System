package com.cinema.payment.gateway;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockPaymentGateway implements PaymentGateway {
    
    @Override
    public PaymentGatewayResult charge(BigDecimal amount, String method) {
        if ("SIMULATE_FAIL".equals(method)) {
            return new PaymentGatewayResult(GatewayStatus.FAILED, null);
        }
        if ("SIMULATE_TIMEOUT".equals(method)) {
            try {
                // Sleep long enough to trigger the TimeoutException in PaymentService
                Thread.sleep(5000); 
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new PaymentGatewayResult(GatewayStatus.TIMEOUT, null);
        }
        
        // Success case
        return new PaymentGatewayResult(GatewayStatus.SUCCESS, "txn_" + UUID.randomUUID().toString());
    }
}
