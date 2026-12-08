package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.OptionPriceSnapshot;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.UUID;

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

    private Integer optionPosition;

    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(name = "group_id", length = 16)
    private UUID groupId;

    @Column(length = 100)
    private String groupName;

    @Column(length = 100)
    private String optionItemName;

    @Column(name = "base_price", nullable = false)
    private Long basePrice;

    @Column(name = "sell_price", nullable = false)
    private Long sellPrice;

    public OptionPriceSnapshot snapshot() {
        return new OptionPriceSnapshot(groupId, groupName, menuOptionItem.getId(), optionItemName, basePrice, sellPrice);
    }

}
