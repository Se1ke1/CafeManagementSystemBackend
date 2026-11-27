package com.example.cafemanagementsystem.domains.menu.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 옵션 항목. 예: "ICE"(추가금 0원), "샷 추가"(추가금 500원) */
@Entity
@Table(name = "option_item")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OptionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id")
    private OptionGroup group;

    @Column(nullable = false, length = 50)
    private String name;

    private int extraPrice;

    public OptionItem(OptionGroup group, String name, int extraPrice) {
        this.group = group;
        this.name = name;
        this.extraPrice = extraPrice;
    }
}