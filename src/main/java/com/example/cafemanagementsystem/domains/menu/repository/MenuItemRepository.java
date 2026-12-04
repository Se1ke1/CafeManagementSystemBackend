package com.example.cafemanagementsystem.domains.menu.repository;

import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuItemRepository extends JpaRepository<MenuItem, String> {

}
