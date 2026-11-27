package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.domains.audit.service.AuditService;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.entity.Menu;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.example.cafemanagementsystem.domains.menu.entity.OptionGroup;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayloads.*;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
import com.example.cafemanagementsystem.domains.menu.repository.MenuRepository;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrder;
import com.example.cafemanagementsystem.domains.order.repository.CafeOrderItemRepository;
import com.example.cafemanagementsystem.domains.order.repository.CafeOrderItemRepository.MenuSalesRow;
import com.example.cafemanagementsystem.global.exception.BusinessException;
import com.example.cafemanagementsystem.global.exception.ErrorCode;
import com.example.cafemanagementsystem.global.sse.SseBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MenuService {

    private final CategoryRepository categoryRepository;
    private final MenuRepository menuRepository;
    private final CafeOrderItemRepository orderItemRepository;
    private final SseBroker sseBroker;
    private final AuditService auditService;

    // ================= 고객용 =================

    /** CUS-03 카테고리별 메뉴 조회 (categoryId가 없으면 전체) */
    @Transactional(readOnly = true)
    public List<CategoryResponse> getCategories() {
        return categoryRepository.findAllByOrderByDisplayOrderAsc().stream()
                .map(c -> new CategoryResponse(c.getId(), c.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MenuSummary> getMenus(Long categoryId) {
        List<Menu> menus = categoryId == null
                ? menuRepository.findByDeletedFalseOrderByDisplayOrderAsc()
                : menuRepository.findByCategoryIdAndDeletedFalseOrderByDisplayOrderAsc(categoryId);
        return menus.stream()
                .filter(m -> m.getStatus() != MenuStatus.HIDDEN)
                .map(this::toSummary)
                .toList();
    }

    /** CUS-04 메뉴 상세 확인 */
    @Transactional(readOnly = true)
    public MenuDetail getMenuDetail(Long id) {
        Menu menu = findActive(id);
        if (menu.getStatus() == MenuStatus.HIDDEN) {
            throw new BusinessException(ErrorCode.MENU_NOT_FOUND);
        }
        return toDetail(menu);
    }

    /** CUS-06 인기 메뉴 추천: 취소되지 않은 주문에서 많이 팔린 순서 */
    @Transactional(readOnly = true)
    public List<MenuSummary> getPopularMenus(int limit) {
        List<MenuSalesRow> ranking = orderItemRepository.findSalesRanking(CafeOrder.OrderStatus.CANCELLED);
        return ranking.stream()
                .map(row -> menuRepository.findByIdAndDeletedFalse(row.getMenuId()))
                .flatMap(Optional::stream)
                .filter(m -> m.getStatus() != MenuStatus.HIDDEN)
                .limit(limit)
                .map(this::toSummary)
                .toList();
    }

    // ================= 직원용 (STF-09 ~ STF-13) =================

    /** 숨김 메뉴까지 포함한 전체 목록 */
    @Transactional(readOnly = true)
    public List<MenuSummary> getAllMenusForStaff() {
        return menuRepository.findByDeletedFalseOrderByDisplayOrderAsc().stream()
                .map(this::toSummary)
                .toList();
    }

    /** STF-09 신규 메뉴 등록 */
    @Transactional
    public MenuDetail createMenu(String actor, MenuRequest request) {
        Category category = findCategory(request.categoryId());
        int nextOrder = menuRepository.findByDeletedFalseOrderByDisplayOrderAsc().size() + 1;

        Menu menu = new Menu(category, request.name(), request.description(), request.price(), nextOrder);
        applyOptionGroups(menu, request.optionGroups());
        menuRepository.save(menu);

        afterChange(actor, "MENU_CREATE", menu.getId(), menu.getName());
        return toDetail(menu);
    }

    /** STF-10 메뉴 정보 수정 (옵션은 통째로 새로 맞춥니다) */
    @Transactional
    public MenuDetail updateMenu(String actor, Long id, MenuRequest request) {
        Menu menu = findActive(id);
        Category category = findCategory(request.categoryId());

        menu.update(category, request.name(), request.description(), request.price());
        menu.clearOptionGroups();
        applyOptionGroups(menu, request.optionGroups());

        afterChange(actor, "MENU_UPDATE", id, menu.getName());
        return toDetail(menu);
    }

    /** STF-11 판매 상태 변경 (ON_SALE / SOLD_OUT / HIDDEN) */
    @Transactional
    public void changeStatus(String actor, Long id, String status) {
        Menu menu = findActive(id);
        MenuStatus next = parseStatus(status);
        menu.changeStatus(next);
        afterChange(actor, "MENU_STATUS", id, next.name());
    }

    /** STF-12 메뉴 삭제 (주문 기록을 위해 실제 삭제 대신 표시만 합니다) */
    @Transactional
    public void deleteMenu(String actor, Long id) {
        Menu menu = findActive(id);
        menu.markDeleted();
        afterChange(actor, "MENU_DELETE", id, menu.getName());
    }

    /** STF-13 메뉴 순서 조정: 넘겨준 순서대로 1, 2, 3... 을 부여합니다 */
    @Transactional
    public void reorder(String actor, List<Long> menuIds) {
        int order = 1;
        for (Long id : menuIds) {
            findActive(id).changeDisplayOrder(order++);
        }
        afterChange(actor, "MENU_REORDER", null, menuIds.toString());
    }

    // ================= 내부 도우미 =================

    private void applyOptionGroups(Menu menu, List<OptionGroupRequest> groups) {
        if (groups == null) {
            return;
        }
        int groupOrder = 1;
        for (OptionGroupRequest g : groups) {
            OptionGroup group = menu.addOptionGroup(g.name(), g.required(), g.multiple(), groupOrder++);
            if (g.items() != null) {
                for (OptionItemRequest i : g.items()) {
                    group.addItem(i.name(), i.extraPrice());
                }
            }
        }
    }

    /** 변경 후 감사 로그를 남기고, 고객 화면에 "메뉴가 바뀌었다"고 알립니다 (SYS-02). */
    private void afterChange(String actor, String action, Long targetId, String detail) {
        auditService.record(actor, action, "MENU", targetId == null ? null : targetId.toString(), detail);
        sseBroker.publishAfterCommit("menus", "changed");
    }

    private Menu findActive(Long id) {
        return menuRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
    }

    private Category findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.CATEGORY_NOT_FOUND));
    }

    private MenuStatus parseStatus(String status) {
        try {
            return MenuStatus.valueOf(status);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
    }

    private MenuSummary toSummary(Menu m) {
        return new MenuSummary(
                m.getId(),
                m.getCategory().getId(),
                m.getName(),
                m.getPrice(),
                m.getStatus().name(),
                m.getStatus() == MenuStatus.SOLD_OUT,
                m.getDisplayOrder());
    }

    private MenuDetail toDetail(Menu m) {
        List<OptionGroupDto> groups = m.getOptionGroups().stream()
                .map(g -> new OptionGroupDto(
                        g.getId(),
                        g.getName(),
                        g.isRequired(),
                        g.isMultiple(),
                        g.getItems().stream()
                                .map(i -> new OptionItemDto(i.getId(), i.getName(), i.getExtraPrice()))
                                .toList()))
                .toList();
        return new MenuDetail(
                m.getId(),
                m.getCategory().getId(),
                m.getCategory().getName(),
                m.getName(),
                m.getDescription(),
                m.getPrice(),
                m.getStatus().name(),
                groups);
    }
}