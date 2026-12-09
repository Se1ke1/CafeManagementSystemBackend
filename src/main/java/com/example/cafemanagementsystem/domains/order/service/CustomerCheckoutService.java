package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartLine;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartReplace;
import com.example.cafemanagementsystem.domains.cart.service.CatalogPricingService;
import com.example.cafemanagementsystem.domains.cart.service.MemberCartService;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CreateOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.MockResult;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderDetail;
import com.example.cafemanagementsystem.domains.order.payload.OrderChanged;
import com.example.cafemanagementsystem.domains.order.repository.CheckoutStore;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;

@Service
@RequiredArgsConstructor
public class CustomerCheckoutService {
    private final UserRepository users;
    private final MemberCartService carts;
    private final CatalogPricingService pricing;
    private final SessionQuoteStore quotes;
    private final CheckoutStore orders;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;

    /** An empty result records a declined payment attempt and commits it for idempotent retries. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Optional<OrderDetail> confirm(CheckoutOwner owner, UUID key, CreateOrder request, HttpSession session) {
        UUID member = owner.memberId();
        if (member != null) {
            // Cart edits and payments share the account lock, including requests from another device.
            users.lockActiveById(member).orElseThrow(() -> new BaseException(INVALID_CREDENTIALS));
        }
        String digest = fingerprint(request);
        var previous = orders.findAttempt(owner, key);
        if (previous.isPresent()) {
            var attempt = previous.get();
            if (!digest.equals(attempt.digest())) throw new BaseException(IDEMPOTENCY_CONFLICT);
            return attempt.declined() ? Optional.empty() : Optional.of(orders.original(owner, attempt.orderId()));
        }
        if (orders.isConsumed(owner, request.quoteId())) throw new BaseException(QUOTE_CONSUMED);
        var snapshot = quotes.findActive(session, request.quoteId())
                .filter(found -> Objects.equals(member, found.memberId()))
                .orElseThrow(() -> new BaseException(QUOTE_EXPIRED));
        if (snapshot.cartVersion() != null) {
            carts.requireMatchingCart(member, snapshot.cartVersion(), snapshot.selections());
        }
        var lines = pricing.priceForCheckout(snapshot.selections());
        lines.forEach(CatalogPricingService::requireAvailable);
        var quote = snapshot.quote();
        if (!quote.items().equals(lines.stream().map(CartLine::pricing).toList())) {
            throw new BaseException(PRICE_CHANGED);
        }
        if (quotes.findActive(session, quote.quoteId()).isEmpty()) throw new BaseException(QUOTE_EXPIRED);
        if (request.mockResult() == MockResult.DECLINED) {
            orders.decline(owner, key, digest);
            return Optional.empty();
        }
        var approved = orders.approve(owner, key, digest, request, quote);
        if (snapshot.cartVersion() != null) {
            carts.replace(member, new CartReplace(snapshot.cartVersion(), List.of()));
        }
        events.publishEvent(new OrderChanged.ForOwner(member, approved.id(), approved.status(), approved.version(), approved.updatedAt()));
        return Optional.of(approved);
    }

    private String fingerprint(CreateOrder request) {
        // Serializing the validated DTO normalizes property order, UUIDs and the default mock result.
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
