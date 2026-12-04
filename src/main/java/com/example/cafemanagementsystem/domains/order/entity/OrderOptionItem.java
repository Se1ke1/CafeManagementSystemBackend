package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;

@Entity
@Table(name = "order_option_item")
@SuperBuilder
@RequiredArgsConstructor
public class OrderOptionItem extends BaseEntity {

    @JoinColumn(name = "order_item_id", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY)
    private OrderItem orderItem;

    @JoinColumn(name = "menu_option_item_id", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY)
    private MenuOptionItem menuOptionItem;

    @Column(name = "base_price", nullable = false)
    private Long basePrice;

    @Column(name = "sell_price", nullable = false)
    private Long sellPrice;

}
