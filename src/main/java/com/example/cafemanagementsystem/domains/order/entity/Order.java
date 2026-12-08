package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.BatchSize;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Getter
@Table(name = "`order`")
@SuperBuilder
@RequiredArgsConstructor
public class Order extends BaseEntity {

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @OrderBy("linePosition, id")
    @BatchSize(size = 64)
    private List<OrderItem> orderItems;

    @Column(name = "base_price")
    private Long basePrice;

    @Column(name = "sell_price")
    private Long sellPrice;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @ColumnDefault("'RECEIVED'")
    @Column(nullable = false, length = 16)
    private KitchenStatus kitchenStatus = KitchenStatus.RECEIVED;

    @Builder.Default
    @ColumnDefault("1")
    @Column(nullable = false)
    private long kitchenVersion = 1;

    @Column(length = 200)
    private String cancelReason;

    public static String displayNumber(UUID id) {
        return id.toString().substring(28);
    }

}
