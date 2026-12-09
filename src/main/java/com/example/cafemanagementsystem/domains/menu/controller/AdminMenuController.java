package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload.*;
import com.example.cafemanagementsystem.domains.menu.payload.MenuWrite;
import com.example.cafemanagementsystem.domains.menu.service.AdminMenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/admin/menu")
public class AdminMenuController {
    private final AdminMenuService menus;

    @GetMapping
    public BaseResponse<List<MenuSummary>> list(@RequestParam(required = false) String categoryId,
                                                @RequestParam(required = false) MenuStatus status) {
        return BaseResponse.success(menus.list(categoryId == null ? null : id(categoryId), status));
    }

    @GetMapping("/{menuId}")
    public BaseResponse<MenuDetail> detail(@PathVariable String menuId) {
        return BaseResponse.success(menus.detail(id(menuId)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<MenuDetail> create(@RequestBody MenuWrite write) {
        return BaseResponse.success(menus.create(write));
    }

    @DeleteMapping("/{menuId}")
    public BaseResponse<Void> withdraw(@PathVariable String menuId) {
        menus.withdraw(id(menuId));
        return BaseResponse.success(null);
    }

    @PutMapping("/display-order")
    public BaseResponse<List<MenuSummary>> reorder(@RequestBody MenuWrite.Reorder order) {
        return BaseResponse.success(menus.reorder(order));
    }

    @PutMapping("/{menuId}")
    public BaseResponse<MenuDetail> replace(@PathVariable String menuId, @RequestBody MenuWrite write) {
        return BaseResponse.success(menus.replace(id(menuId), write));
    }

    @PatchMapping("/{menuId}/status")
    public BaseResponse<MenuDetail> status(@PathVariable String menuId, @RequestBody MenuWrite.StatusUpdate update) {
        return BaseResponse.success(menus.updateStatus(id(menuId), update.status()));
    }

    private static UUID id(String value) {
        return BaseEntity.parseId(value).orElseThrow(() -> new BaseException(BaseExceptionStatus.INVALID_CATALOG_ID));
    }
}
