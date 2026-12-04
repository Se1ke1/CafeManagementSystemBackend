package com.example.cafemanagementsystem.domains.order.repository;

import com.example.cafemanagementsystem.domains.order.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, String> {

}
