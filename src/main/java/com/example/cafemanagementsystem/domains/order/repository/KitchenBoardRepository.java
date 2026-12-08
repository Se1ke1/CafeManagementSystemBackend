package com.example.cafemanagementsystem.domains.order.repository;

import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.entity.Order;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KitchenBoardRepository extends Repository<Order, UUID> {
    interface Header {
        UUID getId();
        KitchenStatus getStatus();
        long getVersion();
        Date getCreatedAt();
        long getTotalSellAmount();
    }

    @Query("""
            select o.id as id, o.kitchenStatus as status, o.kitchenVersion as version,
                   o.createdAt as createdAt, o.sellPrice as totalSellAmount
            from Order o where o.state = true and o.id = :id
            """)
    Optional<Header> findHeader(UUID id);

    @Query("""
            select o.id as id, o.kitchenStatus as status, o.kitchenVersion as version,
                   o.createdAt as createdAt, o.sellPrice as totalSellAmount
            from Order o
            where o.state = true and o.kitchenStatus in :statuses
              and (:afterTime is null or o.createdAt > :afterTime
                   or (o.createdAt = :afterTime and o.id > :afterId))
            order by o.createdAt, o.id
            """)
    List<Header> findHeaders(@Param("statuses") Collection<KitchenStatus> statuses,
                             @Param("afterTime") Date afterTime, @Param("afterId") UUID afterId,
                             Pageable page);

    interface ItemRow {
        UUID getOrderId();
        UUID getItemId();
        String getMenuName();
        int getQuantity();
        String getOptionName();
    }

    @Query("""
            select line.order.id as orderId, line.id as itemId, coalesce(line.menuName, menu.name) as menuName,
                   line.quantity as quantity, coalesce(selection.optionItemName, choice.itemName) as optionName
            from OrderItem line
            join line.menuItem menu
            left join line.selectedItems selection on selection.state = true
            left join selection.menuOptionItem choice
            where line.order.id in :ids and line.state = true
            order by line.linePosition, line.createdAt, line.id, selection.optionPosition, selection.createdAt, selection.id
            """)
    List<ItemRow> findItems(@Param("ids") Collection<UUID> ids);
}
