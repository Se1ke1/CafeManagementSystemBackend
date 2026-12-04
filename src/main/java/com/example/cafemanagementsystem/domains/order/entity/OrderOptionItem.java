package com.example.cafemanagementsystem.domains.order.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;

public class OrderOptionItem extends BaseEntity {
    private OrderItem orderOption;
    private MenuOptionItem menuOptionItem;
}
