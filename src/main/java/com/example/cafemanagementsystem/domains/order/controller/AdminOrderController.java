package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.order.entity.Order;
import com.example.cafemanagementsystem.domains.order.payload.OrderPayload;
import com.example.cafemanagementsystem.domains.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/order")
public class AdminOrderController {
    private final OrderService orderService;

    /**
     * 주문 목록 받아오기
     * */
    @GetMapping
    public BaseResponse<OrderPayload.OrderList> getOrders() {
        return BaseResponse.success(orderService.getOrders());
    }

    /**
     * 주문 상태 전환
     * 1. 주문 완료로 전환하기
     * 2. 주문 취소하기
     * 3. 주문 상세 내역 추가/삭제/수량 변경 등의 작업 수행하기
     * */

    /**
     * 직원용 주문 생성
     * */

}
