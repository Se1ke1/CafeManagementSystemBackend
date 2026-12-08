package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PricedLine;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.BatchSize;

import java.util.List;

@Entity
@Table(name = "order_item")
@SuperBuilder
@RequiredArgsConstructor
public class OrderItem extends BaseEntity {

    @JoinColumn(name = "order_id", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY)
    private Order order;

    @JoinColumn(name = "menu_item_id", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY)
    private MenuItem menuItem;

    // Nullable for orders that predate checkout snapshots.
    @Column(length = 100)
    private String menuName;

    private Integer linePosition;

    private Long unitBaseAmount;
    private Long unitSellAmount;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @OneToMany(mappedBy = "orderItem", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @OrderBy("optionPosition, id")
    @BatchSize(size = 64)
    private List<OrderOptionItem> selectedItems;

    @Column(name = "base_price", nullable = false)
    private Long basePrice;

    @Column(name = "sell_price", nullable = false)
    private Long sellPrice;

    public PricedLine snapshot() {
        var options = selectedItems.stream().map(OrderOptionItem::snapshot).toList();
        return new PricedLine(menuItem.getId(), menuName, quantity, basePrice, sellPrice, options,
                unitBaseAmount, unitSellAmount, Math.multiplyExact(unitBaseAmount, quantity),
                Math.multiplyExact(unitSellAmount, quantity));
    }
}
