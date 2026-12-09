package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.payload.CatalogChanged;
import com.example.cafemanagementsystem.domains.menu.payload.CategoryWrite;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload.CategoryAdd;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload.CategoryList;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuItemRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.*;

@Service
public class CategoryService {
    private final CategoryRepository categories;
    private final MenuItemRepository menus;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate treeTransaction;

    public CategoryService(CategoryRepository categories, MenuItemRepository menus,
                           ApplicationEventPublisher events, PlatformTransactionManager transactions) {
        this.categories = categories;
        this.menus = menus;
        this.events = events;
        this.treeTransaction = new TransactionTemplate(transactions);
        this.treeTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
    }

    public List<CategoryList> getAllCategories() {
        return categories.findVisibleCategories();
    }

    public CategoryList create(CategoryWrite write) {
        return save(null, write, MENU_CATEGORY_NOT_FOUND);
    }

    public CategoryList replace(UUID id, CategoryWrite write) {
        return save(id, write, MENU_CATEGORY_NOT_FOUND);
    }

    public void addLegacyCategory(CategoryAdd legacy) {
        var parent = legacy.upperCategory();
        UUID parentId = parent == null ? null : BaseEntity.parseId(parent)
                .orElseThrow(() -> new BaseException(INVALID_CATALOG_ID));
        CategoryWrite write;
        try {
            write = new CategoryWrite(legacy.categoryName(), parentId);
        } catch (IllegalArgumentException invalid) {
            throw new BaseException(INVALID_CATEGORY_WRITE, invalid);
        }
        save(null, write, CATEGORY_NOT_FOUND);
    }

    private CategoryList save(UUID id, CategoryWrite write, BaseExceptionStatus missingParent) {
        return change(tree -> {
            Category target = id == null ? Category.builder().build() : require(tree, id, MENU_CATEGORY_NOT_FOUND);
            UUID parentId = write.parentId();
            Category parent = parentId == null ? null : require(tree, parentId, missingParent);
            var visited = new HashSet<UUID>();
            for (Category ancestor = parent; ancestor != null; ancestor = tree.get(parentId(ancestor))) {
                if (ancestor.getId().equals(id) || !visited.add(ancestor.getId())) throw new BaseException(CATEGORY_CYCLE);
            }
            for (Category sibling : tree.values()) {
                // The public catalog exposes a legacy category with an inactive parent as a root.
                UUID siblingParent = parentId(sibling);
                if (!tree.containsKey(siblingParent)) siblingParent = null;
                if (!sibling.getId().equals(id) && Objects.equals(parentId, siblingParent)
                        && sibling.getCategoryName().strip().equalsIgnoreCase(write.categoryName())) {
                    throw new BaseException(CATEGORY_NAME_CONFLICT);
                }
            }
            target.setCategoryName(write.categoryName());
            target.setUpperCategory(parent);
            if (id == null) categories.save(target);
            events.publishEvent(CatalogChanged.category(target.getId()));
            return new CategoryList(target.getId(), target.getCategoryName(), parentId);
        });
    }

    public void delete(UUID id) {
        change(tree -> {
            Category target = require(tree, id, MENU_CATEGORY_NOT_FOUND);
            if (tree.values().stream().anyMatch(c -> id.equals(parentId(c))) || menus.existsByCategory_IdAndStateTrue(id)) {
                throw new BaseException(CATEGORY_NOT_EMPTY);
            }
            target.withdraw();
            events.publishEvent(CatalogChanged.category(id));
            return null;
        });
    }

    private static Category require(Map<UUID, Category> tree, UUID id, BaseExceptionStatus missing) {
        Category category = tree.get(id);
        if (category == null) throw new BaseException(missing);
        return category;
    }

    private static UUID parentId(Category category) {
        return category.getUpperCategory() == null ? null : category.getUpperCategory().getId();
    }

    // MySQL's serializable locking range covers inserts, including the first root. Local H2 can
    // have an empty tree with no row to lock, so hold the in-process monitor through commit too.
    private synchronized <T> T change(Function<Map<UUID, Category>, T> mutation) {
        try {
            return treeTransaction.execute(status -> {
                var tree = categories.lockActiveTree().stream()
                        .collect(Collectors.toMap(Category::getId, Function.identity()));
                return mutation.apply(tree);
            });
        } catch (ConcurrencyFailureException conflict) {
            throw new BaseException(CATEGORY_TREE_CHANGED, conflict);
        }
    }
}
