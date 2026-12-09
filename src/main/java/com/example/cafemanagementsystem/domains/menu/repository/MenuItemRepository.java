package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID> {
    boolean existsByCategory_IdAndStateTrue(UUID categoryId);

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

    @Query("""
            select m from MenuItem m where m.state = true and m.category.state = true
            and (:categoryId is null or m.category.id = :categoryId)
            and (:status is null or m.status = :status) order by m.displayOrder, m.id
            """)
    List<MenuItem> findManagedMenus(@Param("categoryId") UUID categoryId, @Param("status") MenuStatus status);

    @Query("select max(m.displayOrder) from MenuItem m where m.category.id = :categoryId and m.state = true")
    Optional<Long> lastPosition(@Param("categoryId") UUID categoryId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MenuItem m where m.category.id = :categoryId and m.state = true order by m.id")
    List<MenuItem> lockCategoryMenus(@Param("categoryId") UUID categoryId);

    @Query("select m from MenuItem m where m.id = :id and m.state = true and m.category.state = true")
    Optional<MenuItem> findManagedMenu(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MenuItem m where m.id = :id and m.state = true")
    Optional<MenuItem> lockForEdit(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select m from MenuItem m where m.id in :ids order by m.id")
    List<MenuItem> lockForCheckout(@Param("ids") Collection<UUID> ids);
}
