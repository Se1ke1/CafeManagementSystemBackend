package com.example.cafemanagementsystem.domains.menu.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.ColumnDefault;

/**
 * 메뉴에서 실제로 선택할 수 있는 개별 옵션(ex. 온도 옵션에서 'COLD' 또는 'HOT'과 같은 실제 선택지)
 * */

@Getter
@Entity
@Table(name = "menu_option_item")
@SuperBuilder
@RequiredArgsConstructor
@AllArgsConstructor
public class MenuOptionItem extends BaseEntity {

    @JoinColumn(name = "menu_option_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private MenuOption option;

    @Column(name = "item_name")
    private String itemName;

    @Column(name = "item_description")
    private String itemDescription;

    @Column(name = "item_image_url")
    private String itemImageUrl;

    // 원가(가격 변동치)
    @Column(name = "base_price")
    private Long basePrice;

    // 실제 판매가(가격 변동치)
    @Column(name = "sell_price")
    private Long sellPrice;

    @ColumnDefault("0")
    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    public void revise(String name, String description, String imageUrl, long basePrice, long sellPrice, int position) {
        this.itemName = name;
        this.itemDescription = description;
        this.itemImageUrl = imageUrl;
        this.basePrice = basePrice;
        this.sellPrice = sellPrice;
        this.displayOrder = position;
    }

    public void withdraw() {
        markInactive();
    }
}
