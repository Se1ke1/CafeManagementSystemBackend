package com.example.cafemanagementsystem.domains.menu.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * 전체 메뉴에 표시될 개별 항목(ex. 아메리카노 등)
 * */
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

    // MenuOption.MenuItemId가 일치하는 항목
    @OneToMany(mappedBy = "menu_item_id", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<MenuOption> options;

    @JoinColumn(referencedColumnName = "category_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
}
