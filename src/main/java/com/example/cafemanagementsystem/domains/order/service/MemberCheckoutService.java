package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartLine;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartReplace;
import com.example.cafemanagementsystem.domains.cart.service.CatalogPricingService;
import com.example.cafemanagementsystem.domains.cart.service.MemberCartService;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CreateOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.MockResult;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderDetail;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderReceipt;
import com.example.cafemanagementsystem.domains.order.repository.CheckoutStore;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;

@Service
@RequiredArgsConstructor
public class MemberCheckoutService {
    private final UserRepository users;
    private final MemberCartService carts;
    private final CatalogPricingService pricing;
    private final SessionQuoteStore quotes;
    private final CheckoutStore orders;
    private final ObjectMapper json;

    /** An empty result records a declined payment attempt and commits it for idempotent retries. */
    @Transactional
    public Optional<OrderDetail> confirm(UUID member, UUID key, CreateOrder request, HttpSession session) {
        // Serialize payment attempts and cart edits on the same existing account, including first orders.
        users.lockActiveById(member).orElseThrow(() -> new BaseException(INVALID_CREDENTIALS));
        String digest = fingerprint(request);
        var previous = orders.findAttempt(member, key);
        if (previous.isPresent()) {
            var attempt = previous.get();
            if (!digest.equals(attempt.digest())) throw new BaseException(IDEMPOTENCY_CONFLICT);
            return attempt.declined() ? Optional.empty() : Optional.of(orders.original(member, attempt.orderId()));
        }
        if (orders.isConsumed(member, request.quoteId())) throw new BaseException(QUOTE_CONSUMED);
        var snapshot = quotes.findActive(session, request.quoteId())
                .filter(found -> member.equals(found.memberId()))
                .orElseThrow(() -> new BaseException(QUOTE_EXPIRED));
        if (snapshot.cartVersion() != null) {
            carts.requireMatchingCart(member, snapshot.cartVersion(), snapshot.selections());
        }
        var lines = pricing.price(snapshot.selections(), Map.of());
        lines.forEach(CatalogPricingService::requireAvailable);
        var quote = snapshot.quote();
        if (!quote.items().equals(lines.stream().map(CartLine::pricing).toList())) {
            throw new BaseException(PRICE_CHANGED);
        }
        if (quotes.findActive(session, quote.quoteId()).isEmpty()) throw new BaseException(QUOTE_EXPIRED);
        if (request.mockResult() == MockResult.DECLINED) {
            orders.decline(member, key, digest);
            return Optional.empty();
        }
        var approved = orders.approve(member, key, digest, request, quote);
        if (snapshot.cartVersion() != null) {
            carts.replace(member, new CartReplace(snapshot.cartVersion(), List.of()));
        }
        return Optional.of(approved);
    }

    @Transactional(readOnly = true)
    public OrderDetail detail(UUID member, UUID orderId) {
        return orders.detail(member, orderId).orElseThrow(() -> new BaseException(CUSTOMER_ORDER_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public OrderReceipt receipt(UUID member, UUID orderId) {
        return orders.receipt(member, orderId).orElseThrow(() -> new BaseException(CUSTOMER_ORDER_NOT_FOUND));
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
