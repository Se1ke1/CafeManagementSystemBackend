package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.domains.menu.entity.*;
import com.example.cafemanagementsystem.domains.menu.payload.CatalogChanged;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload.*;
import com.example.cafemanagementsystem.domains.menu.payload.MenuWrite;
import com.example.cafemanagementsystem.domains.menu.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;

@Service
@RequiredArgsConstructor
public class AdminMenuService {
    private final MenuItemRepository menus;
    private final MenuOptionRepository groups;
    private final MenuOptionItemRepository choices;
    private final CategoryRepository categories;
    private final MenuService catalog;
    private final CatalogImageLifecycle imageLifecycle;
    private final ApplicationEventPublisher events;

    @Transactional(readOnly = true)
    public List<MenuSummary> list(UUID category, MenuStatus status) {
        return menus.findManagedMenus(category, status).stream().map(MenuSummary::new).toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MenuDetail detail(UUID id) {
        return catalog.detail(menus.findManagedMenu(id).orElseThrow(() -> new BaseException(MENU_NOT_FOUND)));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MenuDetail create(MenuWrite write) {
        Category category = lockCategory(write.categoryId());
        imageLifecycle.menuChange(null, List.of(), write);
        var menu = MenuItem.builder().displayOrder(nextPosition(category.getId())).build();
        setMenuFields(menu, category, write);
        menus.save(menu);
        writeGroups(menu, write.optionGroups(), List.of());
        events.publishEvent(CatalogChanged.menu(menu.getId()));
        return catalog.detail(menu);
    }

    @Transactional
    public void withdraw(UUID id) {
        forEdit(id).withdraw();
        events.publishEvent(CatalogChanged.menu(id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<MenuSummary> reorder(MenuWrite.Reorder order) {
        // The category lock serializes new members of the category; row locks serialize deletes and checkout.
        lockCategory(order.categoryId());
        var remaining = activeById(menus.lockCategoryMenus(order.categoryId()));
        if (remaining.size() != order.menuIds().size()) throw new BaseException(CATALOG_CHANGED);
        var result = new ArrayList<MenuSummary>(remaining.size());
        for (UUID id : order.menuIds()) {
            MenuItem menu = remaining.remove(id);
            if (menu == null) throw new BaseException(CATALOG_CHANGED);
            menu.positionAt(result.size());
            result.add(new MenuSummary(menu));
        }
        events.publishEvent(CatalogChanged.category(order.categoryId()));
        return result;
    }

    @Transactional
    public MenuDetail updateStatus(UUID id, MenuStatus status) {
        MenuItem menu = forEdit(id);
        menu.changeStatus(status);
        events.publishEvent(CatalogChanged.menu(id));
        return catalog.detail(menu);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MenuDetail replace(UUID id, MenuWrite write) {
        Category category = lockCategory(write.categoryId());
        MenuItem menu = forEdit(id);
        var existing = groups.findCartGroups(List.of(id));
        imageLifecycle.menuChange(menu, existing, write);
        if (!category.getId().equals(menu.getCategory().getId())) menu.positionAt(nextPosition(category.getId()));
        setMenuFields(menu, category, write);
        writeGroups(menu, write.optionGroups(), existing);
        events.publishEvent(CatalogChanged.menu(id));
        return catalog.detail(menu);
    }

    private static void setMenuFields(MenuItem menu, Category category, MenuWrite write) {
        menu.revise(category, write.name(), write.description(), write.imageUrl(), write.basePrice(),
                write.sellPrice(), write.status(), write.isPopular());
    }

    private void writeGroups(MenuItem menu, List<MenuWrite.Group> requested, List<MenuOption> existing) {
        var remaining = activeById(existing);
        int position = 0;
        for (MenuWrite.Group input : requested) {
            MenuOption group = input.id() == null ? MenuOption.builder().menuItem(menu).build() : take(remaining, input.id());
            group.revise(input.name(), input.description(), input.imageUrl(), input.required(), input.multiple(), position++);
            if (input.id() == null) groups.save(group);
            replaceChoices(group, input);
        }
        remaining.values().forEach(MenuOption::withdraw);
    }

    private Category lockCategory(UUID id) {
        return categories.lockActive(id).orElseThrow(() -> new BaseException(MENU_CATEGORY_NOT_FOUND));
    }

    private long nextPosition(UUID categoryId) {
        long last = menus.lastPosition(categoryId).orElse(-1L);
        if (last < 9_007_199_254_740_991L) return last + 1;
        // Reuse gaps before exceeding the largest position supported by the JSON contract.
        var active = menus.lockCategoryMenus(categoryId);
        active.sort(Comparator.comparingLong(MenuItem::getDisplayOrder)); // Equal ranks retain query order by UUID.
        for (int i = 0; i < active.size(); i++) active.get(i).positionAt(i);
        return active.size();
    }

    private void replaceChoices(MenuOption group, MenuWrite.Group input) {
        var remaining = activeById(input.id() == null ? List.<MenuOptionItem>of() : group.getOptionItems());
        int position = 0;
        for (MenuWrite.Item item : input.items()) {
            MenuOptionItem choice = item.id() == null ? MenuOptionItem.builder().option(group).build() : take(remaining, item.id());
            choice.revise(item.name(), item.description(), item.imageUrl(), item.basePrice(), item.sellPrice(), position++);
            if (item.id() == null) choices.save(choice);
        }
        remaining.values().forEach(MenuOptionItem::withdraw);
    }

    private MenuItem forEdit(UUID id) {
        return menus.lockForEdit(id).filter(menu -> menu.getCategory() != null && menu.getCategory().getState())
                .orElseThrow(() -> new BaseException(MENU_NOT_FOUND));
    }

    private static <T extends BaseEntity> Map<UUID, T> activeById(List<T> entries) {
        return entries.stream().filter(BaseEntity::getState)
                .collect(Collectors.toMap(BaseEntity::getId, Function.identity()));
    }

    private static <T> T take(Map<UUID, T> remaining, UUID id) {
        T entry = remaining.remove(id);
        if (entry == null) throw new BaseException(INVALID_MENU_OPTIONS);
        return entry;
    }
}
