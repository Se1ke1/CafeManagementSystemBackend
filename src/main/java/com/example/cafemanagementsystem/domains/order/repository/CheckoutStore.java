package com.example.cafemanagementsystem.domains.order.repository;

import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PriceQuote;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import com.example.cafemanagementsystem.domains.order.entity.CheckoutAttempt;
import com.example.cafemanagementsystem.domains.order.entity.Order;
import com.example.cafemanagementsystem.domains.order.entity.OrderItem;
import com.example.cafemanagementsystem.domains.order.entity.OrderOptionItem;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CreateOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.NotificationChannel;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.NotificationChoice;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderDetail;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderReceipt;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderSummary;
import com.example.cafemanagementsystem.domains.order.service.CheckoutOwner;
import com.example.cafemanagementsystem.domains.users.entity.User;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class CheckoutStore {
    private final EntityManager entities;

    public record Attempt(String digest, UUID orderId) {
        public boolean declined() { return orderId == null; }
    }

    public Optional<Attempt> findAttempt(CheckoutOwner owner, UUID key) {
        return entities.createQuery("""
                select a from CheckoutAttempt a
                where (a.owner.id = :member or a.kioskSessionId = :guest) and a.requestKey = :key
                """, CheckoutAttempt.class).setParameter("member", owner.memberId())
                .setParameter("guest", owner.kioskSessionId()).setParameter("key", key)
                .getResultList().stream().findFirst().map(a -> new Attempt(a.getDigest(), a.orderId()));
    }

    public boolean isConsumed(CheckoutOwner owner, UUID quoteId) {
        return entities.createQuery("""
                select count(a) from CheckoutAttempt a
                where (a.owner.id = :member or a.kioskSessionId = :guest) and a.paidQuoteId = :quote
                """, Long.class).setParameter("member", owner.memberId()).setParameter("guest", owner.kioskSessionId())
                .setParameter("quote", quoteId).getSingleResult() != 0;
    }

    private CheckoutAttempt newAttempt(CheckoutOwner owner, UUID key, String digest) {
        User member = owner.memberId() == null ? null : entities.getReference(User.class, owner.memberId());
        return new CheckoutAttempt(member, owner.kioskSessionId(), key, digest);
    }

    public void decline(CheckoutOwner owner, UUID key, String digest) {
        entities.persist(newAttempt(owner, key, digest));
    }

    public OrderDetail approve(CheckoutOwner owner, UUID key, String digest, CreateOrder request, PriceQuote quote) {
        List<OrderItem> items = new ArrayList<>();
        var order = Order.builder().orderItems(items).basePrice(quote.totalBaseAmount())
                .sellPrice(quote.totalSellAmount()).build();
        for (var priced : quote.items()) {
            List<OrderOptionItem> selections = new ArrayList<>();
            var line = OrderItem.builder().order(order).linePosition(items.size())
                    .menuItem(entities.getReference(MenuItem.class, priced.menuId())).menuName(priced.menuName())
                    .quantity(priced.quantity()).basePrice(priced.basePrice()).sellPrice(priced.sellPrice())
                    .unitBaseAmount(priced.unitBaseAmount()).unitSellAmount(priced.unitSellAmount())
                    .selectedItems(selections).build();
            items.add(line);
            for (var choice : priced.selectedOptions()) {
                selections.add(OrderOptionItem.builder().orderItem(line).optionPosition(selections.size())
                        .menuOptionItem(entities.getReference(MenuOptionItem.class, choice.optionItemId()))
                        .groupId(choice.groupId()).groupName(choice.groupName()).optionItemName(choice.optionItemName())
                        .basePrice(choice.basePrice()).sellPrice(choice.sellPrice()).build());
            }
        }
        entities.persist(order);
        var attempt = newAttempt(owner, key, digest);
        attempt.approve(order, request);
        entities.persist(attempt);
        return attempt.detail(true);
    }

    private Optional<CheckoutAttempt> approvedOrder(CheckoutOwner owner, UUID orderId) {
        return entities.createQuery("""
                select a from CheckoutAttempt a join fetch a.order o
                where (a.owner.id = :member or a.kioskSessionId = :guest) and o.id = :order and o.state = true
                """, CheckoutAttempt.class).setParameter("member", owner.memberId())
                .setParameter("guest", owner.kioskSessionId()).setParameter("order", orderId)
                .getResultList().stream().findFirst();
    }

    public OrderDetail original(CheckoutOwner owner, UUID orderId) {
        return approvedOrder(owner, orderId).orElseThrow().detail(true);
    }

    public Optional<OrderDetail> detail(CheckoutOwner owner, UUID orderId) {
        return approvedOrder(owner, orderId).map(order -> order.detail(false));
    }

    public Optional<OrderDetail> kitchenDetail(UUID orderId) {
        return entities.createQuery("""
                select a from CheckoutAttempt a join fetch a.order o where o.id = :order and o.state = true
                """, CheckoutAttempt.class).setParameter("order", orderId).getResultList().stream()
                .findFirst().map(attempt -> attempt.detail(false));
    }

    public Optional<OrderReceipt> receipt(CheckoutOwner owner, UUID orderId) {
        return approvedOrder(owner, orderId).map(CheckoutAttempt::receipt);
    }

    public Optional<NotificationChoice> mobilePickupRecipient(UUID orderId) {
        return entities.createQuery("""
                select a.notificationChannel, a.phoneNumber from CheckoutAttempt a
                where a.order.id = :id and a.notificationChannel in :channels
                """, NotificationChoice.class)
                .setParameter("id", orderId)
                .setParameter("channels", List.of(NotificationChannel.SMS, NotificationChannel.KAKAO_ALIMTALK))
                .getResultList().stream().findFirst();
    }

    public List<OrderSummary> history(UUID owner, Date beforeTime, UUID beforeId, int size) {
        return entities.createQuery("""
                select a from CheckoutAttempt a join fetch a.order o
                where a.owner.id = :owner and o.state = true
                  and (:beforeTime is null or a.paidAt < :beforeTime or (a.paidAt = :beforeTime and o.id < :beforeId))
                order by a.paidAt desc, o.id desc
                """, CheckoutAttempt.class).setParameter("owner", owner).setParameter("beforeTime", beforeTime)
                .setParameter("beforeId", beforeId).setMaxResults(size).getResultList().stream()
                .map(a -> OrderSummary.from(a.detail(false))).toList();
    }

    public void refund(UUID orderId, Date refundedAt) {
        entities.createQuery("""
                update CheckoutAttempt a set a.refundedAt = :time
                where a.order.id = :order and a.refundedAt is null
                """).setParameter("time", refundedAt).setParameter("order", orderId).executeUpdate();
    }
}
