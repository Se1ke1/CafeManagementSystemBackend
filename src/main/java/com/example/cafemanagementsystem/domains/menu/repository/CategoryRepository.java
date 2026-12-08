package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
    default Optional<Category> findByUuidString(String id) {
        return BaseEntity.parseId(id).flatMap(this::findById);
    }
}
