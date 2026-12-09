package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
    @Query("""
            select new com.example.cafemanagementsystem.domains.menu.payload.MenuPayload$CategoryList(
                c.id, c.categoryName, parent.id)
            from Category c left join c.upperCategory parent on parent.state = true
            where c.state = true order by c.categoryName, c.id
            """)
    List<MenuPayload.CategoryList> findVisibleCategories();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.id = :id and c.state = true")
    Optional<Category> lockActive(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Category c where c.state = true order by c.id")
    List<Category> lockActiveTree();

    default Optional<Category> findByUuidString(String id) {
        return BaseEntity.parseId(id).flatMap(this::findById);
    }
}
