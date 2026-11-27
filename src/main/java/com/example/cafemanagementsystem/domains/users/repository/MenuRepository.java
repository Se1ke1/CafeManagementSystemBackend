package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.Menu;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MenuRepository extends JpaRepository<Menu, Long> {

    List<Menu> findByDeletedFalseOrderByDisplayOrderAsc();

    List<Menu> findByCategoryIdAndDeletedFalseOrderByDisplayOrderAsc(Long categoryId);

    Optional<Menu> findByIdAndDeletedFalse(Long id);
}