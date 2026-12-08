package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PriceQuote;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.QuoteRequest;
import com.example.cafemanagementsystem.domains.cart.service.CatalogPricingService;
import com.example.cafemanagementsystem.domains.cart.service.MemberCartService;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.CART_MEMBER_REQUIRED;
import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.INVALID_CART_REQUEST;

@Service
@RequiredArgsConstructor
public class OrderQuoteService {
    private final CatalogPricingService catalog;
    private final MemberCartService carts;
    private final SessionQuoteStore quotes;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PriceQuote quote(QuoteRequest request, Account account, HttpSession session) {
        var items = catalog.normalize(request.items());
        if (items.isEmpty()) throw new BaseException(INVALID_CART_REQUEST);
        UUID memberId = account != null && account.role() == Role.USER ? UUID.fromString(account.id()) : null;
        if (request.cartVersion() != null) {
            CatalogPricingService.validateVersion(request.cartVersion());
            if (memberId == null) throw new BaseException(CART_MEMBER_REQUIRED);
            carts.requireMatchingCart(memberId, request.cartVersion(), items);
        }
        var lines = catalog.price(items, Map.of());
        lines.forEach(CatalogPricingService::requireAvailable);
        return quotes.issue(session, catalog.view(0, lines), memberId, request.cartVersion());
    }
}
