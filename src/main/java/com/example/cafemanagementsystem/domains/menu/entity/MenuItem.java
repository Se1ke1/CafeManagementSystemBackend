package com.example.cafemanagementsystem.domains.menu.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

/**
 * 전체 메뉴에 표시될 개별 항목(ex. 아메리카노 등)
 * */
@Getter
@Entity
@Table(name = "menu_item")
@SuperBuilder
@RequiredArgsConstructor
public class MenuItem extends BaseEntity {

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description", nullable = true)
    private String description;

    @Column(name = "image_url", nullable = true)
    private String imageUrl;

    @Builder.Default
    @Column(name = "base_price", nullable = false)
    private Long basePrice = 0L;

    @Builder.Default
    @Column(name = "sell_price", nullable = false)
    private Long sellPrice = 0L;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @ColumnDefault("'ON_SALE'")
    @Column(name = "status", nullable = false, length = 16)
    private MenuStatus status = MenuStatus.ON_SALE;

    @Builder.Default
    @ColumnDefault("false")
    @Column(name = "is_popular", nullable = false)
    private boolean popular = false;

    @Builder.Default
    @ColumnDefault("0")
    @Column(name = "display_order", nullable = false)
    private long displayOrder = 0L;

    @OneToMany(mappedBy = "menuItem", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private List<MenuOption> options;

    @JoinColumn(name = "category_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;

    public void revise(Category category, String name, String description, String imageUrl,
                       long basePrice, long sellPrice, MenuStatus status, boolean popular) {
        this.category = category;
        this.name = name;
        this.description = description;
        this.imageUrl = imageUrl;
        this.basePrice = basePrice;
        this.sellPrice = sellPrice;
        this.status = status;
        this.popular = popular;
    }

    public void positionAt(long position) {
        this.displayOrder = position;
    }

    public void withdraw() {
        markInactive();
    }

    public void changeStatus(MenuStatus status) {
        this.status = status;
    }
}
