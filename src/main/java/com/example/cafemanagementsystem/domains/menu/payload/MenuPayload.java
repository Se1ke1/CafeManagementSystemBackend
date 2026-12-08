package com.example.cafemanagementsystem.domains.menu.payload;

import com.example.cafemanagementsystem.domains.menu.entity.MenuItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOption;
import com.example.cafemanagementsystem.domains.menu.entity.MenuOptionItem;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.UUID;

@Getter
@RequiredArgsConstructor
public class MenuPayload {

    /**
     * 카테고리 목록 조회용
     * */
    public record CategoryList(UUID id, String categoryName, UUID parentId) {}

    /**
     * 카테고리 상세 조회용
     * */
    public record CategoryDetail(

    ) {}

    /**
     * 카테고리 신규 추가용
     * */
    public record CategoryAdd(
            String categoryName,
            String upperCategory
    ) {}

    /**
     * 카테고리 정보 수정용
     * */
    public record CategoryUpdate(
            String categoryId,
            String categoryName,
            String upperCategory
    ) {}

    /**
     * 기존 카테고리 삭제용
     * */
    public record CategoryDelete(
            String categoryId
    ) {}

    /**
     * 메뉴 목록 조회용
     * */
    public record MenuSummary(
            UUID id, UUID categoryId, String name, String imageUrl,
            long basePrice, long sellPrice, MenuStatus status,
            @JsonProperty("isPopular") boolean isPopular, long displayOrder
    ) {
        public MenuSummary(MenuItem menu) {
            this(menu.getId(), menu.getCategory().getId(), menu.getName(), menu.getImageUrl(),
                    menu.getBasePrice(), menu.getSellPrice(), menu.getStatus(), menu.isPopular(), menu.getDisplayOrder());
        }
    }

    public record MenuDetail(
            UUID id, UUID categoryId, String name, String imageUrl,
            long basePrice, long sellPrice, MenuStatus status,
            @JsonProperty("isPopular") boolean isPopular, long displayOrder,
            String description, List<OptionGroup> optionGroups
    ) {
        public MenuDetail(MenuItem menu, List<OptionGroup> groups) {
            this(menu.getId(), menu.getCategory().getId(), menu.getName(), menu.getImageUrl(),
                    menu.getBasePrice(), menu.getSellPrice(), menu.getStatus(), menu.isPopular(), menu.getDisplayOrder(),
                    menu.getDescription(), groups);
        }
    }

    public record OptionGroup(
            UUID id, String name, String description, String imageUrl,
            boolean required, boolean multiple, List<OptionItem> items
    ) {
        public OptionGroup(MenuOption group, List<OptionItem> items) {
            this(group.getId(), group.getOptionName(), group.getOptionDescription(), group.getOptionImageUrl(),
                    group.isRequired(), group.isMultiple(), items);
        }
    }

    public record OptionItem(
            UUID id, String name, String description, String imageUrl, long basePrice, long sellPrice
    ) {
        public OptionItem(MenuOptionItem item) {
            this(item.getId(), item.getItemName(), item.getItemDescription(), item.getItemImageUrl(),
                    item.getBasePrice(), item.getSellPrice());
        }
    }

    // TODO : Record Valid 옵션 주는 어노테이션 찾기
    public record MenuAdd(
            String name,
            String description,
            String imageUrl,

            Long basePrice,
            Long sellPrice,

            List<MenuOptionAdd> options,

            String categoryId
    ) {}

    public record MenuOptionAdd(
            String optionName,
            String optionDescription,
            String optionImageUrl,

            List<MenuOptionItemAdd> optionItems
    ) {}

    public record MenuOptionItemAdd(
            String itemName,
            String itemDescription,
            String itemImageUrl,

            Long basePrice,
            Long sellPrice
    ) {}
}
