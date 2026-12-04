package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, String> {
}
