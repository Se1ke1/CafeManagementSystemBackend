package com.example.cafemanagementsystem.domains.menu.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** 옵션 묶음. 예: "온도"(필수, 하나만 선택), "추가"(선택, 여러 개 선택 가능) */
@Entity
@Table(name = "option_group")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OptionGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "menu_id")
    private Menu menu;

    @Column(nullable = false, length = 50)
    private String name;

    private boolean required;      // 반드시 하나 이상 골라야 하는지
    private boolean multiple;      // 여러 개 고를 수 있는지
    private int displayOrder;

    @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<OptionItem> items = new ArrayList<>();

    public OptionGroup(Menu menu, String name, boolean required, boolean multiple, int displayOrder) {
        this.menu = menu;
        this.name = name;
        this.required = required;
        this.multiple = multiple;
        this.displayOrder = displayOrder;
    }

    public OptionItem addItem(String name, int extraPrice) {
        OptionItem item = new OptionItem(this, name, extraPrice);
        items.add(item);
        return item;
    }
}