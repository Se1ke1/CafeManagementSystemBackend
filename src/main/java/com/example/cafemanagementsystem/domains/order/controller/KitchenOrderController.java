package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard;
import com.example.cafemanagementsystem.domains.order.payload.KitchenOrderState;
import com.example.cafemanagementsystem.domains.order.service.KitchenBoardService;
import com.example.cafemanagementsystem.domains.order.service.KitchenOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/app/manager/orders")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
@RequiredArgsConstructor
public class KitchenOrderController {
    private final KitchenBoardService board;
    private final KitchenOrderService orders;

    @GetMapping
    public BaseResponse<KitchenBoard> list(@RequestParam(required = false) KitchenStatus status,
                                           @RequestParam(required = false) String cursor,
                                           @RequestParam(defaultValue = "20") int limit) {
        return BaseResponse.success(board.list(status, cursor, limit));
    }

    @PatchMapping("/{id}/status")
    public BaseResponse<KitchenOrderState> advance(@PathVariable UUID id, @RequestBody KitchenOrderState.Advance request) {
        return BaseResponse.success(orders.advance(id, request));
    }

    @PostMapping("/{id}/cancel")
    public BaseResponse<KitchenOrderState> cancel(@PathVariable UUID id, @RequestBody KitchenOrderState.Cancel request) {
        return BaseResponse.success(orders.cancel(id, request));
    }
}
