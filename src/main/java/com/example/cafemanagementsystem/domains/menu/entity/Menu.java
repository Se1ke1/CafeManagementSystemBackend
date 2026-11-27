package com.example.cafemanagementsystem.domains.menu.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** 메뉴 (CUS-03, CUS-04, STF-09~13) */
@Entity
@Table(name = "menu")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Menu {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    private int price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MenuStatus status = MenuStatus.ON_SALE;

    private int displayOrder;

    private boolean deleted = false;   // 삭제는 실제로 지우지 않고 표시만 합니다(주문 기록 보존)

    @OneToMany(mappedBy = "menu", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("displayOrder ASC")
    private List<OptionGroup> optionGroups = new ArrayList<>();

    public Menu(Category category, String name, String description, int price, int displayOrder) {
        this.category = category;
        this.name = name;
        this.description = description;
        this.price = price;
        this.displayOrder = displayOrder;
    }

    public void update(Category category, String name, String description, int price) {
        this.category = category;
        this.name = name;
        this.description = description;
        this.price = price;
    }

    public void changeStatus(MenuStatus status) {
        this.status = status;
    }

    public void changeDisplayOrder(int displayOrder) {
        this.displayOrder = displayOrder;
    }

    public void markDeleted() {
        this.deleted = true;
    }

    public OptionGroup addOptionGroup(String name, boolean required, boolean multiple, int displayOrder) {
        OptionGroup group = new OptionGroup(this, name, required, multiple, displayOrder);
        optionGroups.add(group);
        return group;
    }

    public void clearOptionGroups() {
        optionGroups.clear();   // orphanRemoval 때문에 DB에서도 지워집니다.
    }
}