package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import com.example.cafemanagementsystem.domains.menu.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/category")
public class AdminCategoryController {

    private final CategoryService categoryService;

    @PostMapping("/new")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Boolean> addCategory(@RequestBody MenuPayload.CategoryAdd payload) {
        return BaseResponse.success(categoryService.addCategory(payload));
    }

    @PostMapping("/update")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Category> updateCategory(@RequestBody MenuPayload.CategoryUpdate payload) {
        return BaseResponse.success(categoryService.updateCategory(payload));
    }

    @PostMapping("/delete")
    @PreAuthorize("hasRole('ADMIN')")
    public BaseResponse<Boolean> deleteCategory(@RequestBody MenuPayload.CategoryDelete payload) {
        return BaseResponse.success(categoryService.deleteCategory(payload));
    }
}
