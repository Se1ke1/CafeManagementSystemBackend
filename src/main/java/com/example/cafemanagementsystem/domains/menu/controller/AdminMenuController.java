package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.service.MenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/menu")
public class AdminMenuController {

    private final MenuService menuService;

    /**
     * 신규 메뉴 등록
     * */
    @PostMapping("/new")
    public BaseResponse<Boolean> addNewMenu() {
        return null;
    }

    /**
     * 기존 메뉴 수정
     * */
    @PatchMapping("/update")
    public BaseResponse<Boolean> updateMenu() {
        return null;
    }
}
