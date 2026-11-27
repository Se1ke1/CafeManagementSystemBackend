package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.domains.menu.payload.MenuPayloads.*;
import com.example.cafemanagementsystem.domains.menu.service.MenuService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 직원용 메뉴 관리 API (매니저만 접근, STF-09 ~ STF-13) */
@RestController
@RequestMapping("/api/staff/menus")
@RequiredArgsConstructor
public class StaffMenuController {

    private final MenuService menuService;

    @GetMapping
    public List<MenuSummary> list() {
        return menuService.getAllMenusForStaff();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MenuDetail create(Authentication auth, @Valid @RequestBody MenuRequest request) {
        return menuService.createMenu(auth.getName(), request);
    }

    @PutMapping("/{id}")
    public MenuDetail update(Authentication auth, @PathVariable Long id, @Valid @RequestBody MenuRequest request) {
        return menuService.updateMenu(auth.getName(), id, request);
    }

    @PatchMapping("/{id}/status")
    public void changeStatus(Authentication auth, @PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        menuService.changeStatus(auth.getName(), id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication auth, @PathVariable Long id) {
        menuService.deleteMenu(auth.getName(), id);
    }

    @PatchMapping("/order")
    public void reorder(Authentication auth, @Valid @RequestBody ReorderRequest request) {
        menuService.reorder(auth.getName(), request.menuIds());
    }
}