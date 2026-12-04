package com.example.cafemanagementsystem.domains.menu.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.RequiredArgsConstructor;
import lombok.experimental.SuperBuilder;

import java.util.List;

/**
 * 메뉴에서 선택할 수 있는 옵션의 종류(ex. 용량, 온도 등)
 * */

@Entity
@Table(name = "menu_option")
@SuperBuilder
@RequiredArgsConstructor
public class MenuOption extends BaseEntity {

    @JoinColumn(name = "menu_item_id")
    @ManyToOne(fetch = FetchType.LAZY)
    private MenuItem menuItem;

    @Column(name = "option_name", nullable = false)
    private String optionName;

    @Column(name = "option_description", nullable = true)
    private String optionDescription;

    @Column(name = "option_image_url", nullable = true)
    private String optionImageUrl;

    @OneToMany(mappedBy = "option", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private List<MenuOptionItem> optionItems;
}
