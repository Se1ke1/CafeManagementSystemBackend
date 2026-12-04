package com.example.cafemanagementsystem.domains.menu.payload;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;

@Getter
@RequiredArgsConstructor
public class MenuPayload {

    /**
     * 카테고리 목록 조회용
     * */
    public record CategoryList(

    ) {}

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
    public record MenuList(

    ) {}

    public record MenuDetail(

    ) {}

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
