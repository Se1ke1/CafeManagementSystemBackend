package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.domains.menu.payload.MenuPayloads.CategoryResponse;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayloads.MenuDetail;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayloads.MenuSummary;
import com.example.cafemanagementsystem.domains.menu.service.MenuService;
import com.example.cafemanagementsystem.global.sse.SseBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/** 고객 키오스크용 메뉴 API (CUS-03 ~ CUS-06) */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService menuService;
    private final SseBroker sseBroker;

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return menuService.getCategories();
    }

    @GetMapping("/menus")
    public List<MenuSummary> menus(@RequestParam(required = false) Long categoryId) {
        return menuService.getMenus(categoryId);
    }

    @GetMapping("/menus/popular")
    public List<MenuSummary> popular(@RequestParam(defaultValue = "5") int limit) {
        return menuService.getPopularMenus(limit);
    }

    @GetMapping("/menus/{id}")
    public MenuDetail detail(@PathVariable Long id) {
        return menuService.getMenuDetail(id);
    }

    /** 메뉴가 바뀌면 "changed" 알림이 옵니다 (SYS-02 메뉴 동기화) */
    @GetMapping(value = "/menus/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter menuStream() {
        return sseBroker.subscribe("menus");
    }
}