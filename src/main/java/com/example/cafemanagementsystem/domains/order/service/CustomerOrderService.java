package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CancelOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderDetail;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderHistory;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderReceipt;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderState;
import com.example.cafemanagementsystem.domains.order.payload.KitchenOrderState;
import com.example.cafemanagementsystem.domains.order.repository.CheckoutStore;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.CUSTOMER_ORDER_NOT_FOUND;
import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.INVALID_ORDER_HISTORY;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerOrderService {
    private final CheckoutStore checkout;
    private final OrderRepository orders;
    private final KitchenOrderService kitchen;

    public OrderHistory history(UUID member, String cursor, String limit) {
        int size = 20;
        if (limit != null) {
            try {
                size = Integer.parseInt(limit);
            } catch (NumberFormatException ex) {
                throw new BaseException(INVALID_ORDER_HISTORY);
            }
            if (size < 1 || size > 100) throw new BaseException(INVALID_ORDER_HISTORY);
        }
        var before = OrderCursor.parse(cursor, INVALID_ORDER_HISTORY);
        var rows = checkout.history(member, before.time(), before.id(), size + 1);
        if (rows.size() <= size) return new OrderHistory(rows, null);
        var last = rows.get(size - 1);
        return new OrderHistory(rows.subList(0, size), OrderCursor.encode(last.createdAt(), last.id()));
    }

    public OrderDetail detail(CheckoutOwner owner, UUID orderId) {
        return checkout.detail(owner, orderId).orElseThrow(() -> new BaseException(CUSTOMER_ORDER_NOT_FOUND));
    }

    public OrderReceipt receipt(CheckoutOwner owner, UUID orderId) {
        return checkout.receipt(owner, orderId).orElseThrow(() -> new BaseException(CUSTOMER_ORDER_NOT_FOUND));
    }

    public OrderState status(CheckoutOwner owner, UUID orderId) {
        var state = ownedProgress(owner, orderId);
        return OrderState.from(orderId, state.getStatus(), state.getVersion(), state.getUpdatedAt().toInstant());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderState cancel(CheckoutOwner owner, UUID orderId, CancelOrder request) {
        ownedProgress(owner, orderId);
        kitchen.cancel(orderId, new KitchenOrderState.Cancel(request.expectedVersion(), request.reason()));
        return status(owner, orderId);
    }

    private OrderRepository.Progress ownedProgress(CheckoutOwner owner, UUID orderId) {
        return orders.findCustomerProgress(owner.memberId(), owner.kioskSessionId(), orderId)
                .orElseThrow(() -> new BaseException(CUSTOMER_ORDER_NOT_FOUND));
    }
}
