package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.domains.order.payload.OrderPayloads.*;
import com.example.cafemanagementsystem.domains.order.service.OrderService;
import com.example.cafemanagementsystem.global.sse.SseBroker;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** 고객 키오스크용 주문 API (CUS-12 ~ CUS-20) */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final SseBroker sseBroker;

    /** CUS-12 금액 미리보기 */
    @PostMapping("/quote")
    public QuoteResponse quote(@Valid @RequestBody QuoteRequest request) {
        return orderService.quote(request.items());
    }

    /** CUS-13 ~ CUS-17 주문 확정, 결제, 주문번호 발급 */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@Valid @RequestBody OrderRequest request) {
        return orderService.createOrder(request);
    }

    @GetMapping("/{orderNo}")
    public OrderResponse get(@PathVariable String orderNo) {
        return orderService.getOrder(orderNo);
    }

    /** CUS-19 주문 상태 조회 */
    @GetMapping("/{orderNo}/status")
    public StatusResponse status(@PathVariable String orderNo) {
        return orderService.getStatus(orderNo);
    }

    /** CUS-16 영수증 */
    @GetMapping("/{orderNo}/receipt")
    public ReceiptResponse receipt(@PathVariable String orderNo) {
        return orderService.getReceipt(orderNo);
    }

    /** CUS-18 주문 취소 */
    @PostMapping("/{orderNo}/cancel")
    public StatusResponse cancel(@PathVariable String orderNo) {
        return orderService.cancelByCustomer(orderNo);
    }

    /** CUS-20 주문 완료 알림: 이 주문의 상태가 바뀌면 바로 알려 줍니다. */
    @GetMapping(value = "/{orderNo}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@PathVariable String orderNo) {
        return sseBroker.subscribe("order:" + orderNo);
    }
}