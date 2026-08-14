package com.cinema.sse.controller;

import com.cinema.sse.dto.SeatEventMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
@RequestMapping("/showtimes")
public class SseController implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(SseController.class);
    private static final long SSE_TIMEOUT = 3600000L; // 1 hour timeout

    private final RedisMessageListenerContainer redisMessageListenerContainer;
    private final ObjectMapper objectMapper;
    private final Map<Long, List<SseEmitter>> emittersMap = new ConcurrentHashMap<>();

    public SseController(RedisMessageListenerContainer redisMessageListenerContainer, ObjectMapper objectMapper) {
        this.redisMessageListenerContainer = redisMessageListenerContainer;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void init() {
        redisMessageListenerContainer.addMessageListener(this, new PatternTopic("showtime:*:seats"));
    }

    @GetMapping("/{id}/seat-events")
    public SseEmitter streamSeatEvents(@PathVariable Long id) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        
        List<SseEmitter> emitters = emittersMap.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        Runnable cleanup = () -> {
            emitters.remove(emitter);
            if (emitters.isEmpty()) {
                emittersMap.remove(id);
            }
        };

        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        // Send initial connect event to verify connection works
        try {
            emitter.send(SseEmitter.event().name("connect").data("Connected to showtime " + id));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }

        return emitter;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        
        log.debug("Received SSE payload on channel {}: {}", channel, body);
        
        // Extract showtimeId from channel: "showtime:123:seats"
        try {
            String[] parts = channel.split(":");
            if (parts.length >= 3) {
                Long showtimeId = Long.parseLong(parts[1]);
                List<SseEmitter> emitters = emittersMap.get(showtimeId);
                
                if (emitters != null && !emitters.isEmpty()) {
                    SeatEventMessage eventMsg = objectMapper.readValue(body, SeatEventMessage.class);
                    broadcast(emitters, eventMsg);
                }
            }
        } catch (Exception e) {
            log.error("Failed to process message from channel {}", channel, e);
        }
    }

    private void broadcast(List<SseEmitter> emitters, SeatEventMessage eventMsg) {
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("seat-update").data(eventMsg));
            } catch (Exception e) {
                log.debug("Failed to send SSE event, removing emitter", e);
                emitter.completeWithError(e);
            }
        }
    }

    @Scheduled(fixedRate = 15000)
    public void sendHeartbeat() {
        emittersMap.forEach((showtimeId, emitters) -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().name("ping").data("heartbeat"));
                } catch (Exception e) {
                    emitter.completeWithError(e);
                }
            }
        });
    }
}
