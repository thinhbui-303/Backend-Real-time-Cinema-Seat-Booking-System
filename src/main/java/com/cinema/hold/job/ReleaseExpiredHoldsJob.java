package com.cinema.hold.job;

import com.cinema.hold.service.HoldService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "spring.task.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class ReleaseExpiredHoldsJob {

    private final HoldService holdService;

    @Scheduled(fixedDelayString = "5000")
    public void run() {
        holdService.releaseExpiredHolds();
    }
}
