package com.example.cafemanagementsystem.domains.order.repository;

import com.example.cafemanagementsystem.domains.order.entity.OrderOptionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderOptionItemRepository extends JpaRepository<OrderOptionItem, UUID> {
}
