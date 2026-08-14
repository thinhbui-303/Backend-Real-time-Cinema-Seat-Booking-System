package com.cinema.hold.interceptor;

import com.cinema.exception.TooManyRequestsException;
import com.cinema.security.UserPrincipal;
import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Refill;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final ProxyManager<byte[]> proxyManager;

    public RateLimitInterceptor(ProxyManager<byte[]> proxyManager) {
        this.proxyManager = proxyManager;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof UserPrincipal)) {
            // Unauthenticated users will be handled by security filters, but if it reaches here, let it pass or block?
            // Usually, this endpoint is secured anyway.
            return true;
        }

        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        Long userId = principal.getId();
        byte[] key = ("rate:hold:" + userId).getBytes();

        Bandwidth limit = Bandwidth.classic(10, Refill.greedy(10, Duration.ofMinutes(1)));
        BucketConfiguration configuration = BucketConfiguration.builder()
                .addLimit(limit)
                .build();

        ConsumptionProbe probe = proxyManager.builder().build(key, configuration).tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            return true;
        } else {
            throw new TooManyRequestsException("You have exceeded the maximum allowed hold requests. Please try again later.");
        }
    }
}
