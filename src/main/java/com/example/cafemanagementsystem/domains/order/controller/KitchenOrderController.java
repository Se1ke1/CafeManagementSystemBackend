package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard;
import com.example.cafemanagementsystem.domains.order.payload.KitchenOrderState;
import com.example.cafemanagementsystem.domains.order.service.KitchenBoardService;
import com.example.cafemanagementsystem.domains.order.service.KitchenOrderService;
import com.example.cafemanagementsystem.domains.order.service.OrderStreams;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/app/manager/orders")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'ADMIN')")
@RequiredArgsConstructor
public class KitchenOrderController {
    private final KitchenBoardService board;
    private final KitchenOrderService orders;
    private final OrderStreams streams;

    @GetMapping("/{id}")
    public BaseResponse<KitchenBoard.Detail> detail(@PathVariable UUID id) {
        return BaseResponse.success(board.detail(id));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(@AuthenticationPrincipal Account account, HttpSession session) throws IOException {
        return streams.open(account, null, session);
    }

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
