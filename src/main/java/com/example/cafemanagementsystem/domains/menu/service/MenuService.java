package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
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
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MenuService {
    private final MenuItemRepository menuItemRepository;
    private final MenuOptionRepository menuOptionRepository;
    private final MenuOptionItemRepository menuOptionItemRepository;
    private final CategoryRepository categoryRepository;


    @Transactional(readOnly = true)
    public List<MenuPayload.MenuSummary> getMenuList(String categoryId) {
        UUID category = categoryId == null ? null : parseId(categoryId);
        return menuItemRepository.findVisibleMenus(category, false, Limit.unlimited()).stream()
                .map(MenuPayload.MenuSummary::new).toList();
    }

    @Transactional(readOnly = true)
    public List<MenuPayload.MenuSummary> getPopularMenus(String limit) {
        int count;
        try {
            count = limit == null ? 5 : Integer.parseInt(limit);
        } catch (NumberFormatException e) {
            throw new BaseException(BaseExceptionStatus.INVALID_POPULAR_MENU_LIMIT);
        }
        if (count < 1 || count > 100) {
            throw new BaseException(BaseExceptionStatus.INVALID_POPULAR_MENU_LIMIT);
        }
        return menuItemRepository.findVisibleMenus(null, true, Limit.of(count)).stream()
                .map(MenuPayload.MenuSummary::new).toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MenuPayload.MenuDetail getMenuDetail(String menuId) {
        UUID id = parseId(menuId);
        MenuItem menu = menuItemRepository.findVisibleMenu(id)
                .orElseThrow(() -> new BaseException(BaseExceptionStatus.MENU_NOT_FOUND));
        return detail(menu);
    }

    MenuPayload.MenuDetail detail(MenuItem menu) {
        Map<MenuOption, List<MenuPayload.OptionItem>> choicesByGroup = new LinkedHashMap<>();
        for (MenuOptionItem item : menuOptionItemRepository.findVisibleChoices(menu.getId())) {
            choicesByGroup.computeIfAbsent(item.getOption(), group -> new ArrayList<>())
                    .add(new MenuPayload.OptionItem(item));
        }
        List<MenuPayload.OptionGroup> groups = choicesByGroup.entrySet().stream()
                .map(entry -> new MenuPayload.OptionGroup(entry.getKey(), entry.getValue())).toList();
        return new MenuPayload.MenuDetail(menu, groups);
    }

    private UUID parseId(String value) {
        return BaseEntity.parseId(value).orElseThrow(() -> new BaseException(BaseExceptionStatus.INVALID_CATALOG_ID));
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
