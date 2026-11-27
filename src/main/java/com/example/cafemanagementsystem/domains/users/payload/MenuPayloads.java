package com.example.cafemanagementsystem.domains.menu.payload;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class MenuPayloads {

    // ----- 응답 -----

    public record CategoryResponse(Long id, String name) {}

    public record OptionItemDto(Long id, String name, int extraPrice) {}

    public record OptionGroupDto(Long id, String name, boolean required, boolean multiple,
                                 List<OptionItemDto> items) {}

    /** 목록용 요약 */
    public record MenuSummary(Long id, Long categoryId, String name, int price,
                              String status, boolean soldOut, int displayOrder) {}

    /** 상세용 (옵션 포함) */
    public record MenuDetail(Long id, Long categoryId, String categoryName, String name,
                             String description, int price, String status,
                             List<OptionGroupDto> optionGroups) {}

    // ----- 요청 -----

    public record OptionItemRequest(
            @NotBlank(message = "옵션 이름을 입력해 주세요.") String name,
            @Min(value = 0, message = "추가 금액은 0 이상이어야 합니다.") int extraPrice
    ) {}

    public record OptionGroupRequest(
            @NotBlank(message = "옵션 그룹 이름을 입력해 주세요.") String name,
            boolean required,
            boolean multiple,
            List<OptionItemRequest> items
    ) {}

    public record MenuRequest(
            @NotNull(message = "카테고리를 선택해 주세요.") Long categoryId,
            @NotBlank(message = "메뉴 이름을 입력해 주세요.") String name,
            String description,
            @Min(value = 0, message = "가격은 0 이상이어야 합니다.") int price,
            List<OptionGroupRequest> optionGroups
    ) {}

    public record StatusRequest(@NotNull(message = "상태를 입력해 주세요.") String status) {}

    /** 메뉴 순서 조정: 원하는 순서대로 메뉴 id를 나열 */
    public record ReorderRequest(@NotEmpty(message = "순서 목록이 비어 있습니다.") List<Long> menuIds) {}
}