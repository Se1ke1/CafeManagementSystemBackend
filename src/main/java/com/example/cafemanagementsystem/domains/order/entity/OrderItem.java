package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;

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

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @OneToMany(mappedBy = "orderItem", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<OrderOptionItem> selectedItems;

    @Column(name = "base_price", nullable = false)
    private Long basePrice;

    @Column(name = "sell_price", nullable = false)
    private Long sellPrice;
}
