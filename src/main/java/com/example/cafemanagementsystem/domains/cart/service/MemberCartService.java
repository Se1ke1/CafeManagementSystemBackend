package com.example.cafemanagementsystem.domains.cart.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.cart.entity.MemberCart;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.*;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;

@Service
@RequiredArgsConstructor
public class MemberCartService {
    private final EntityManager entities;
    private final UserRepository users;
    private final CatalogPricingService pricing;

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CartView get(UUID accountId) {
        var cart = entities.find(MemberCart.class, accountId);
        if (cart == null) {
            return pricing.view(0, List.of());
        }
        var saved = cart.savedSelections();
        return pricing.view(cart.getVersion(), pricing.price(List.copyOf(saved.keySet()), saved));
    }

    @Transactional
    public CartView replace(UUID accountId, CartReplace request) {
        CatalogPricingService.validateVersion(request.expectedVersion());
        var normalized = pricing.normalize(request.items());
        // The account row exists before the first cart, so competing first saves lock the same row.
        var owner = users.lockActiveById(accountId).orElseThrow(() -> new BaseException(INVALID_CREDENTIALS));
        var cart = entities.find(MemberCart.class, accountId);
        long version = cart == null ? 0 : cart.getVersion();
        if (version != request.expectedVersion()) {
            throw new BaseException(CART_VERSION_CONFLICT);
        }
        CatalogPricingService.validateVersion(version + 1);
        Map<CartItemInput, String> saved = cart == null ? Map.of() : cart.savedSelections();
        var lines = pricing.price(normalized, saved);
        Map<CartItemInput, String> nextSelections = new LinkedHashMap<>();
        for (CartLine line : lines) {
            String label = saved.get(line.selection());
            if (line.availability() == Availability.AVAILABLE) {
                label = CatalogPricingService.selectionLabel(line.pricing());
            } else if (label == null) {
                CatalogPricingService.requireAvailable(line);
            }
            nextSelections.put(line.selection(), label);
        }
        if (cart == null) {
            cart = new MemberCart(owner);
            entities.persist(cart);
        }
        cart.replace(nextSelections);
        return pricing.view(cart.getVersion(), lines);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public void requireMatchingCart(UUID accountId, long version, List<CartItemInput> normalizedItems) {
        var cart = entities.find(MemberCart.class, accountId);
        long savedVersion = cart == null ? 0 : cart.getVersion();
        if (version != savedVersion) {
            throw new BaseException(CART_VERSION_CONFLICT);
        }
        Set<CartItemInput> saved = cart == null ? Set.of() : cart.savedSelections().keySet();
        if (!saved.equals(Set.copyOf(normalizedItems))) {
            throw new BaseException(CART_VERSION_CONFLICT);
        }
    }
}
