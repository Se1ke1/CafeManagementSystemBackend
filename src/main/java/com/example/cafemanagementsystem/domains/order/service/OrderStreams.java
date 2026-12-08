package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.order.payload.OrderChanged;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class OrderStreams {
    private final UserRepository users;
    private final Set<Subscription> subscriptions = ConcurrentHashMap.newKeySet();

    private record Subscription(UUID accountId, Role role, UUID orderId, HttpSession session, SseEmitter emitter) {
        boolean accepts(OrderChanged.ForOwner event) {
            return role != Role.USER || (accountId.equals(event.ownerId())
                    && (orderId == null || orderId.equals(event.change().orderId())));
        }
    }

    public ResponseEntity<SseEmitter> open(Account account, UUID orderId, HttpSession session) throws IOException {
        var emitter = new SseEmitter(300_000L);
        var subscriber = new Subscription(UUID.fromString(account.id()), account.role(), orderId, session, emitter);
        Runnable remove = () -> subscriptions.remove(subscriber);
        emitter.onCompletion(remove);
        emitter.onError(error -> remove.run());
        emitter.onTimeout(() -> close(subscriber));
        emitter.send(SseEmitter.event().comment("connected").reconnectTime(1500));
        subscriptions.add(subscriber);
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM).cacheControl(CacheControl.noStore().noTransform())
                .header("X-Accel-Buffering", "no").body(emitter);
    }

    @Async
    @TransactionalEventListener
    public void committed(OrderChanged.ForOwner event) {
        for (var subscriber : subscriptions) {
            if (subscriber.accepts(event)) {
                send(subscriber, SseEmitter.event().name("order-changed").data(event.change(), MediaType.APPLICATION_JSON));
            }
        }
    }

    @Scheduled(fixedDelay = 12_000)
    public void heartbeat() {
        for (var subscriber : subscriptions) send(subscriber, SseEmitter.event().comment("heartbeat"));
    }

    private void send(Subscription subscriber, SseEmitter.SseEventBuilder message) {
        try {
            // An established connection can outlive a logout or an account's active role.
            if (!subscriber.accountId().toString().equals(subscriber.session().getAttribute(AccountAuthenticationFilter.ACCOUNT_ID))
                    || !users.existsByIdAndStateTrueAndRole(subscriber.accountId(), subscriber.role())) {
                close(subscriber);
                return;
            }
            subscriber.emitter().send(message);
        } catch (IllegalStateException invalidated) {
            close(subscriber);
        } catch (IOException disconnected) {
            subscriptions.remove(subscriber);
        }
    }

    private void close(Subscription subscriber) {
        if (subscriptions.remove(subscriber)) subscriber.emitter().complete();
    }

    @PreDestroy
    public void shutdown() {
        subscriptions.forEach(this::close);
    }
}
