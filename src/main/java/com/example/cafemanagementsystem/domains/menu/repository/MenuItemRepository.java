package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID> {
    String VISIBLE_MENUS = """
            select m from MenuItem m
            where m.state = true and m.category.state = true and m.status <> HIDDEN
            """;

    @Query(VISIBLE_MENUS + """
            and (:categoryId is null or m.category.id = :categoryId)
            and (:popularOnly = false or m.popular = true)
            order by m.displayOrder, m.id
            """)
    List<MenuItem> findVisibleMenus(@Param("categoryId") UUID categoryId,
                                    @Param("popularOnly") boolean popularOnly, Limit limit);

    @Query(VISIBLE_MENUS + "and m.id = :id")
    Optional<MenuItem> findVisibleMenu(@Param("id") UUID id);

    @Query(VISIBLE_MENUS + "and m.id in :ids")
    List<MenuItem> findVisibleMenusByIds(@Param("ids") Collection<UUID> ids);
}
