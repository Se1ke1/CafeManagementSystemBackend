package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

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

    default Optional<Category> findByUuidString(String id) {
        return BaseEntity.parseId(id).flatMap(this::findById);
    }
}
