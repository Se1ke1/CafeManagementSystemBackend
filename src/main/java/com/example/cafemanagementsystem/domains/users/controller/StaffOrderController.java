package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.domains.order.entity.CafeOrder.OrderStatus;
import com.example.cafemanagementsystem.domains.order.payload.OrderPayloads.OrderResponse;
import com.example.cafemanagementsystem.domains.order.payload.OrderPayloads.StatusChangeRequest;
import com.example.cafemanagementsystem.domains.order.service.OrderService;
import com.example.cafemanagementsystem.global.sse.SseBroker;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/** 직원용 주문 관리 API (STF-04 ~ STF-07). 매니저와 직원 모두 사용 가능. */
@RestController
@RequestMapping("/api/staff/orders")
@RequiredArgsConstructor
public class StaffOrderController {

    private final OrderService orderService;
    private final SseBroker sseBroker;

    /** STF-04 실시간 주문 목록 (?status=RECEIVED 처럼 상태별 조회 가능) */
    @GetMapping
    public List<OrderResponse> list(@RequestParam(required = false) OrderStatus status) {
        return orderService.getOrdersForStaff(status);
    }

    /** STF-05 주문 상세 */
    @GetMapping("/{id}")
    public OrderResponse detail(@PathVariable Long id) {
        return orderService.getOrderForStaff(id);
    }

    /** STF-06 주문 상태 변경 */
    @PatchMapping("/{id}/status")
    public OrderResponse changeStatus(Authentication auth, @PathVariable Long id,
                                      @Valid @RequestBody StatusChangeRequest request) {
        return orderService.changeStatus(auth.getName(), id, request.status());
    }

    /** STF-07 주문 취소 처리 */
    @PostMapping("/{id}/cancel")
    public void cancel(Authentication auth, @PathVariable Long id) {
        orderService.cancelByStaff(auth.getName(), id);
    }

    /** SYS-03 주문 실시간 동기화: 새 주문이나 상태 변경이 있으면 알림이 옵니다. */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return sseBroker.subscribe("orders");
    }
}