package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.order.payload.OrderPayload;
import com.example.cafemanagementsystem.domains.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/app/order")
public class OrderController {

    private final OrderService orderService;

    /**
     * 주문 생성
     * */
    public BaseResponse<Boolean> placeOrder(OrderPayload.OrderRequest request) {
        return BaseResponse.success(orderService.placeOrder(request));
    }

    /**
     * 사용자 주문 조회
     * */
    public BaseResponse<OrderPayload.OrderDetail> orderDetail() { // TODO : 로그인된 사용자 또는 정해진 문자열 기준 조회
        return null;
    }
}
