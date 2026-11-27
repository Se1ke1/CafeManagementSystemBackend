package com.example.cafemanagementsystem.domains.order.repository;

import com.example.cafemanagementsystem.domains.order.entity.CafeOrder;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CafeOrderItemRepository extends JpaRepository<CafeOrderItem, Long> {

    /** 메뉴별 판매 수량 (projection). 필드 이름은 getMenuId, getQuantity와 맞춰야 합니다. */
    interface MenuSalesRow {
        Long getMenuId();
        Long getQuantity();
    }

    /** 취소되지 않은 주문 기준, 많이 팔린 메뉴 순서 */
    @Query("select i.menu.id as menuId, sum(i.quantity) as quantity " +
            "from CafeOrderItem i " +
            "where i.order.status <> :excluded and i.menu is not null " +
            "group by i.menu.id " +
            "order by sum(i.quantity) desc")
    List<MenuSalesRow> findSalesRanking(@Param("excluded") CafeOrder.OrderStatus excluded);
}