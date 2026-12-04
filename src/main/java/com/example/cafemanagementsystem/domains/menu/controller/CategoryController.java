package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/category")
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 카테고리 전체 조회
     * */
    @GetMapping
    public BaseResponse<List<Category>> getAllCategories() {
        return BaseResponse.success(categoryService.getAllCategories());
    }
}
