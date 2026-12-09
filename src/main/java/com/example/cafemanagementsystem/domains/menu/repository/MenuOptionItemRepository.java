package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MenuOptionItemRepository extends JpaRepository<MenuOptionItem, UUID> {
    @Query("""
            select item from MenuOptionItem item
            join fetch item.option g
            where g.menuItem.id = :menuId and g.state = true and item.state = true
            order by g.displayOrder, g.id, item.displayOrder, item.id
            """)
    List<MenuOptionItem> findVisibleChoices(@Param("menuId") UUID menuId);
}
