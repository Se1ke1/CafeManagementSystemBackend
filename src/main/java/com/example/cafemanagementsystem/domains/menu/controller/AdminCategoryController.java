package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.payload.CategoryWrite;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload.CategoryList;
import com.example.cafemanagementsystem.domains.menu.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.INVALID_CATALOG_ID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/admin/category")
public class AdminCategoryController {
    private final CategoryService categories;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<CategoryList> create(@RequestBody CategoryWrite write) {
        return BaseResponse.success(categories.create(write));
    }

    @PutMapping("/{categoryId}")
    public BaseResponse<CategoryList> replace(@PathVariable String categoryId, @RequestBody CategoryWrite write) {
        return BaseResponse.success(categories.replace(id(categoryId), write));
    }

    @DeleteMapping("/{categoryId}")
    public BaseResponse<Void> delete(@PathVariable String categoryId) {
        categories.delete(id(categoryId));
        return BaseResponse.success(null);
    }

    private static UUID id(String value) {
        return BaseEntity.parseId(value).orElseThrow(() -> new BaseException(INVALID_CATALOG_ID));
    }
}
