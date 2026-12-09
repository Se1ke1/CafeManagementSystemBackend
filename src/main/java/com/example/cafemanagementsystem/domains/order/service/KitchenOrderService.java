package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenOrderState;
import com.example.cafemanagementsystem.domains.order.payload.OrderChanged;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
import com.example.cafemanagementsystem.domains.order.repository.CheckoutStore;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;
import static com.example.cafemanagementsystem.domains.order.entity.KitchenStatus.*;

@Service
@Transactional
@RequiredArgsConstructor
public class KitchenOrderService {
    private final OrderRepository orders;
    private final CheckoutStore checkout;
    private final SimulatedPickupMessagingApi pickupMessaging;
    private final ApplicationEventPublisher events;

    public KitchenOrderState advance(UUID id, KitchenOrderState.Advance request) {
        if (request.status() == null) throw new BaseException(INVALID_KITCHEN_REQUEST);
        KitchenStatus previous = switch (request.status()) {
            case PREPARING -> RECEIVED;
            case READY -> PREPARING;
            case COMPLETED -> READY;
            default -> throw new BaseException(INVALID_KITCHEN_REQUEST);
        };
        return transition(id, request.expectedVersion(), previous, request.status(), null);
    }

    public KitchenOrderState cancel(UUID id, KitchenOrderState.Cancel request) {
        String reason = request.reason() == null ? null : request.reason().strip();
        if (reason != null && (reason.isEmpty() || reason.codePointCount(0, reason.length()) > 200)) {
            throw new BaseException(INVALID_KITCHEN_REQUEST);
        }
        return transition(id, request.expectedVersion(), RECEIVED, CANCELLED, reason);
    }

    private KitchenOrderState transition(UUID id, Long version, KitchenStatus previous, KitchenStatus next, String reason) {
        if (version == null || version < 1 || version > 9_007_199_254_740_991L) {
            throw new BaseException(INVALID_KITCHEN_REQUEST);
        }
        Date updatedAt = new Date();
        int changed = orders.transition(id, version, previous, next, updatedAt, reason);
        var current = orders.findProgress(id).orElseThrow(() -> new BaseException(ORDER_NOT_FOUND));
        if (changed == 0) {
            throw new BaseException(current.getVersion() == version ? INVALID_STATUS_TRANSITION : VERSION_CONFLICT);
        }
        if (next == CANCELLED) checkout.refund(id, updatedAt);
        if (next == READY) {
            checkout.mobilePickupRecipient(id).ifPresent(recipient ->
                    pickupMessaging.send(id, recipient, updatedAt.toInstant()));
        }
        events.publishEvent(new OrderChanged.ForOwner(current.getOwnerId(), id, next, current.getVersion(), updatedAt.toInstant()));
        return new KitchenOrderState(id, current.getStatus(), current.getVersion(), current.getUpdatedAt().toInstant());
    }
}
