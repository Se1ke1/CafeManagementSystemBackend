package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.domains.menu.payload.CatalogChanged;
import jakarta.annotation.PreDestroy;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CatalogStreams {
    private final Set<SseEmitter> subscribers = ConcurrentHashMap.newKeySet();

    public ResponseEntity<SseEmitter> open() throws IOException {
        var emitter = new SseEmitter(300_000L);
        emitter.onCompletion(() -> subscribers.remove(emitter));
        emitter.onError(error -> subscribers.remove(emitter));
        emitter.onTimeout(() -> close(emitter));
        emitter.send(SseEmitter.event().comment("connected").reconnectTime(1500));
        subscribers.add(emitter);
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .cacheControl(CacheControl.noStore().noTransform())
                .header("X-Accel-Buffering", "no").body(emitter);
    }

    @Async
    @TransactionalEventListener
    public void committed(CatalogChanged change) {
        for (var emitter : subscribers) {
            send(emitter, SseEmitter.event().name("changed").data(change, MediaType.APPLICATION_JSON));
        }
    }

    @Scheduled(fixedDelay = 12_000)
    public void heartbeat() {
        for (var emitter : subscribers) send(emitter, SseEmitter.event().comment("heartbeat"));
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder message) {
        try {
            emitter.send(message);
        } catch (IOException | IllegalStateException disconnected) {
            subscribers.remove(emitter);
        }
    }

    private void close(SseEmitter emitter) {
        if (subscribers.remove(emitter)) emitter.complete();
    }

    @PreDestroy
    public void shutdown() {
        subscribers.forEach(this::close);
    }
}
