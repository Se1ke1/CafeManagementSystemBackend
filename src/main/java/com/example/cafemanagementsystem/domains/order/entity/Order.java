package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;
//
//@Entity
//@Table(name = "order")
//@SuperBuilder
//@RequiredArgsConstructor
public class Order extends BaseEntity {

    private List<OrderItem> orderItems;

    private Long basePrice;
    private Long sellPrice;

}
