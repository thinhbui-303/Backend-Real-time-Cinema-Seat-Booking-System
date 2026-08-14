package com.cinema.sse.service;
import com.cinema.sse.dto.SeatEventMessage;

import com.cinema.showtime.enums.ShowtimeSeatStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;

@Component
public class SeatEventPublisher {
    
    private static final Logger log = LoggerFactory.getLogger(SeatEventPublisher.class);
    
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public SeatEventPublisher(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishSeatEvent(Long showtimeId, List<Long> seatIds, ShowtimeSeatStatus newStatus) {
        SeatEventMessage message = new SeatEventMessage(showtimeId, seatIds, newStatus, Instant.now());
        String channel = "showtime:" + showtimeId + ":seats";
        
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendEvent(channel, message);
                }
            });
        } else {
            // Fallback if not in a transaction
            sendEvent(channel, message);
        }
    }
    
    private void sendEvent(String channel, SeatEventMessage message) {
        try {
            String jsonPayload = objectMapper.writeValueAsString(message);
            redisTemplate.convertAndSend(channel, jsonPayload);
            log.debug("Published seat event to channel {}: {}", channel, jsonPayload);
        } catch (Exception e) {
            log.error("Failed to publish seat event to channel {}", channel, e);
        }
    }
}
