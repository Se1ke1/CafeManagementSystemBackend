package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.domains.menu.entity.Menu;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 주문 항목. 메뉴 이름과 가격은 주문 당시 값을 복사해 둡니다.
 * (나중에 메뉴 가격이 바뀌어도 과거 주문과 영수증이 그대로 유지되도록)
 */
@Entity
@Table(name = "order_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CafeOrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private CafeOrder order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "menu_id")
    private Menu menu;

    @Column(nullable = false, length = 100)
    private String menuName;

    private int unitPrice;          // 옵션 추가금이 포함된 한 잔(개) 가격
    private int quantity;
    private int lineAmount;         // unitPrice * quantity

    @Column(length = 255)
    private String optionSummary;   // 예: "ICE, 샷 추가"

    public CafeOrderItem(CafeOrder order, Menu menu, String menuName, int unitPrice,
                         int quantity, int lineAmount, String optionSummary) {
        this.order = order;
        this.menu = menu;
        this.menuName = menuName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
        this.lineAmount = lineAmount;
        this.optionSummary = optionSummary;
    }
}