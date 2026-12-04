package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuOptionItemRepository extends JpaRepository<MenuOptionItem, String> {
    
}
