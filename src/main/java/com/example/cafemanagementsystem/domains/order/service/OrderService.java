package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.domains.order.payload.OrderPayload;
import com.example.cafemanagementsystem.domains.order.repository.OrderItemRepository;
import com.example.cafemanagementsystem.domains.order.repository.OrderOptionItemRepository;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderOptionItemRepository orderOptionItemRepository;

    /**
     * 주문 전체 목록 조회
     * */
    public OrderPayload.OrderList getOrders() {
        return null;
    }

    /**
     * 주문 중 필터링 사용 조회
     * */
    public OrderPayload.OrderList getOrders(String filter) {// TODO : 실제 필터 객체 만들어서 다양한 필터링 가능하도록 하기
        return null;
    }

    /**
     * 단일 주문 상세 조회
     * */
    public OrderPayload.OrderDetail getOrderDetails(String orderId) {
        return null;
    }

    /**
     * 주문 생성
     * */
    public boolean placeOrder(OrderPayload.OrderRequest request) {
        return false;
    }

    /**
     * 주문 수정
     * */
    public boolean updateOrder(OrderPayload.OrderUpdateRequest request) {
        return false;
    }



}
