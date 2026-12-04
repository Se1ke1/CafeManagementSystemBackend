package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;

import java.util.List;


public class OrderItem extends BaseEntity {
    private MenuItem menuItem;
    private Integer quantity;
    private List<OrderOptionItem> selectedItems;

    private Long basePrice;
    private Long sellPrice;
}
