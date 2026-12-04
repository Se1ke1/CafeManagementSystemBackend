package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import com.example.cafemanagementsystem.domains.menu.service.MenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.awt.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/menu")
public class MenuController {

    private final MenuService menuService;

    /**
     * 메뉴 전체 확인
     * */
    @GetMapping
    public BaseResponse<MenuPayload.MenuList> getAllMenu() {
        return BaseResponse.success(menuService.getMenuList());
    }

    /**
     * 메뉴 상세 확인
     * */
    @GetMapping("/{id}")
    public BaseResponse<MenuPayload.MenuDetail> menuDetail(@PathVariable String id) {
        return BaseResponse.success(menuService.getMenuDetail(id));
    }
}
