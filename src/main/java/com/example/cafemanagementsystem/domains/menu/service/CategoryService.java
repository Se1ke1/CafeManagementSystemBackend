package com.example.cafemanagementsystem.domains.menu.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public List<MenuPayload.CategoryList> getAllCategories() {
        return categoryRepository.findVisibleCategories();
    }

    public Category getCategoryById(String id) {
        return categoryRepository.findByUuidString(id).orElse(null);
    }

    @Transactional
    public Boolean addCategory(MenuPayload.CategoryAdd payload) {
        String categoryName = payload.categoryName();
        String upperCategoryId = payload.upperCategory();

        // TODO : categoryName과 upperCategoryId에 대하여 UNIQUE CONSTRAINT 체크
        // 이유 : 어느 한 카테고리 이하에서 동일한 카테고리명이 노출되는 것을 방지

        Category upperCategory = categoryRepository.findByUuidString(upperCategoryId).orElse(null);

        Date now = new Date();

        Category newCategory = Category.builder()
                .createdAt(now)
                .updatedAt(now)
                .categoryName(categoryName)
                .upperCategory(upperCategory)
                .build();

        categoryRepository.save(newCategory);

        return true;
    }

    @Transactional
    public Category updateCategory(MenuPayload.CategoryUpdate payload) {
        Category category = categoryRepository.findByUuidString(payload.categoryId()).orElseThrow(
                () -> new BaseException(BaseExceptionStatus.CATEGORY_NOT_FOUND)
        );
        String categoryName = payload.categoryName();
        String upperCategoryId = payload.upperCategory();

        Date now = new Date();

        Category upperCategory = categoryRepository.findByUuidString(upperCategoryId).orElse(null);

        category.setCategoryName(categoryName);
        category.setUpperCategory(upperCategory);

        categoryRepository.save(category);

        return category;
    }

    @Transactional
    public Boolean deleteCategory(MenuPayload.CategoryDelete payload) {
        Category category = categoryRepository.findByUuidString(payload.categoryId()).orElseThrow(
                () -> new BaseException(BaseExceptionStatus.CATEGORY_NOT_FOUND)
        );

        categoryRepository.delete(category);

        return true;
    }
}
