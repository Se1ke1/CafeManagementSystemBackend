package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartItemInput;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartLine;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartView;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PriceQuote;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class SessionQuoteStore {
    private static final String ATTRIBUTE = SessionQuoteStore.class.getName();
    private static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final int MAX_ACTIVE_QUOTES = 64;
    private final Clock clock;

    public SessionQuoteStore() {
        this(Clock.systemUTC());
    }

    SessionQuoteStore(Clock clock) {
        this.clock = clock;
    }

    public record Snapshot(PriceQuote quote, List<CartItemInput> selections, UUID memberId, Long cartVersion) {}

    public PriceQuote issue(HttpSession session, CartView cart, UUID memberId, Long cartVersion) {
        synchronized (WebUtils.getSessionMutex(session)) {
            Instant now = clock.instant();
            var quotes = active(session, now);
            if (quotes.size() >= MAX_ACTIVE_QUOTES) throw new BaseException(BaseExceptionStatus.TOO_MANY_ACTIVE_QUOTES);
            var quote = new PriceQuote(UUID.randomUUID(), now.plus(LIFETIME),
                    cart.items().stream().map(CartLine::pricing).toList(), cart.totalBaseAmount(), cart.totalSellAmount());
            var snapshot = new Snapshot(quote, cart.items().stream().map(CartLine::selection).toList(), memberId, cartVersion);
            quotes.put(quote.quoteId(), snapshot);
            session.setAttribute(ATTRIBUTE, quotes);
            return quote;
        }
    }

    public Optional<Snapshot> findActive(HttpSession session, UUID quoteId) {
        if (session == null) return Optional.empty();
        synchronized (WebUtils.getSessionMutex(session)) {
            return Optional.ofNullable(active(session, clock.instant()).get(quoteId));
        }
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, Snapshot> active(HttpSession session, Instant now) {
        var quotes = (Map<UUID, Snapshot>) session.getAttribute(ATTRIBUTE);
        if (quotes == null) return new HashMap<>();
        quotes.values().removeIf(snapshot -> !now.isBefore(snapshot.quote().expiresAt()));
        return quotes;
    }
}
