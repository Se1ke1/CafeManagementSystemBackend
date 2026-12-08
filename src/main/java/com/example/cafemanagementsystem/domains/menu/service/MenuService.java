package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOption;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuItemRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuOptionItemRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuOptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MenuService {
    private final MenuItemRepository menuItemRepository;
    private final MenuOptionRepository menuOptionRepository;
    private final MenuOptionItemRepository menuOptionItemRepository;
    private final CategoryRepository categoryRepository;


    /**
     * DB에서 전체 메뉴 목록을 조회 후 FE에서 요구하는 형태로 가공 후 전달
     * */
    public MenuPayload.MenuList getMenuList() {
        return new MenuPayload.MenuList();
    }

    /**
     * DB에서 특정 메뉴를 조회 후 FE에서 요구하는 형태로 가공 후 전달
     * */
    public MenuPayload.MenuDetail getMenuDetail(String menuId) {
        return new MenuPayload.MenuDetail();
    }

    /**
     * 신규 메뉴 추가 요청
     * */
    public Boolean addMenu(MenuPayload.MenuAdd payload) {
        Category category = categoryRepository.findByUuidString(payload.categoryId()).orElseThrow(
                () -> new BaseException(BaseExceptionStatus.CATEGORY_NOT_FOUND)
        );

        MenuItem menuItem = MenuItem.builder()
                .name(payload.name())
                .description(payload.description())
                .imageUrl(payload.imageUrl())
                .basePrice(payload.basePrice())
                .sellPrice(payload.sellPrice())
                .category(category)
                .build();
        menuItemRepository.save(menuItem);

        List<MenuPayload.MenuOptionAdd> options = payload.options();
        for (MenuPayload.MenuOptionAdd option : options) {
            MenuOption newMenuOption = MenuOption.builder()
                    .optionName(option.optionName())
                    .optionDescription(option.optionDescription())
                    .optionImageUrl(option.optionImageUrl())
                    .menuItem(menuItem)
                    .build();
            menuOptionRepository.save(newMenuOption);

            List<MenuPayload.MenuOptionItemAdd> items = option.optionItems();
            for (MenuPayload.MenuOptionItemAdd item : items) {
                MenuOptionItem newMenuOptionItem = MenuOptionItem.builder()
                        .itemName(item.itemName())
                        .itemDescription(item.itemDescription())
                        .itemImageUrl(item.itemImageUrl())
                        .basePrice(item.basePrice())
                        .sellPrice(item.sellPrice())
                        .option(newMenuOption)
                        .build();
                menuOptionItemRepository.save(newMenuOptionItem);
            }
        }

        return true;
    }

    /**
     * 메뉴 정보 수정 요청
     * */

    /**
     * 메뉴 삭제 요청
     * */
}
