package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface MenuOptionItemRepository extends JpaRepository<MenuOptionItem, UUID> {
    
}
