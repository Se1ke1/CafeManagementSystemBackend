package com.example.cafemanagementsystem.domains.menu.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 메뉴 카테고리 (CUS-03 카테고리별 조회) */
@Entity
@Table(name = "category")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    private int displayOrder;

    public Category(String name, int displayOrder) {
        this.name = name;
        this.displayOrder = displayOrder;
    }
}