package com.example.cafemanagementsystem.domains.menu.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.menu.payload.MenuPayload;
import com.example.cafemanagementsystem.domains.menu.service.CatalogStreams;
import com.example.cafemanagementsystem.domains.menu.service.MenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/menu")
public class MenuController {

    private final MenuService menuService;
    private final CatalogStreams streams;

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream() throws IOException {
        return streams.open();
    }

    /**
     * 메뉴 전체 확인
     * */
    @GetMapping
    public BaseResponse<List<MenuPayload.MenuSummary>> getAllMenu(@RequestParam(required = false) String categoryId) {
        return BaseResponse.success(menuService.getMenuList(categoryId));
    }

    @GetMapping("/popular")
    public BaseResponse<List<MenuPayload.MenuSummary>> popularMenus(@RequestParam(required = false) String limit) {
        return BaseResponse.success(menuService.getPopularMenus(limit));
    }

    /**
     * 메뉴 상세 확인
     * */
    @GetMapping("/{id}")
    public BaseResponse<MenuPayload.MenuDetail> menuDetail(@PathVariable String id) {
        return BaseResponse.success(menuService.getMenuDetail(id));
    }
}
