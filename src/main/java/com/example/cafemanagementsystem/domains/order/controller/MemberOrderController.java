package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CreateOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CancelOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderDetail;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderHistory;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderReceipt;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderState;
import com.example.cafemanagementsystem.domains.order.service.MemberCheckoutService;
import com.example.cafemanagementsystem.domains.order.service.MemberOrderService;
import com.example.cafemanagementsystem.domains.order.service.OrderStreams;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.INVALID_CHECKOUT_REQUEST;
import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.PAYMENT_DECLINED;

@RestController
@RequestMapping("/app/users/orders")
@PreAuthorize("hasRole('USER')")
@RequiredArgsConstructor
public class MemberOrderController {
    private final MemberCheckoutService checkout;
    private final MemberOrderService orders;
    private final OrderStreams streams;

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> historyStream(@AuthenticationPrincipal Account account, HttpSession session) throws IOException {
        return streams.open(account, null, session);
    }

    @GetMapping(value = "/{orderId}/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(@AuthenticationPrincipal Account account, @PathVariable String orderId,
                                             HttpSession session) throws IOException {
        UUID id = parseId(orderId);
        orders.status(UUID.fromString(account.id()), id);
        return streams.open(account, id, session);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<OrderDetail> create(@AuthenticationPrincipal Account account,
                                             @RequestHeader("Idempotency-Key") String key,
                                             @RequestBody CreateOrder request, HttpSession session) {
        var result = checkout.confirm(UUID.fromString(account.id()), parseId(key), request, session);
        return BaseResponse.success(result.orElseThrow(() -> new BaseException(PAYMENT_DECLINED)));
    }

    @GetMapping
    public BaseResponse<OrderHistory> history(@AuthenticationPrincipal Account account,
                                              @RequestParam(required = false) String cursor,
                                              @RequestParam(required = false) String limit) {
        return BaseResponse.success(orders.history(UUID.fromString(account.id()), cursor, limit));
    }

    @GetMapping("/{orderId}")
    public BaseResponse<OrderDetail> detail(@AuthenticationPrincipal Account account, @PathVariable String orderId) {
        return BaseResponse.success(orders.detail(UUID.fromString(account.id()), parseId(orderId)));
    }

    @GetMapping("/{orderId}/receipt")
    public BaseResponse<OrderReceipt> receipt(@AuthenticationPrincipal Account account, @PathVariable String orderId) {
        return BaseResponse.success(orders.receipt(UUID.fromString(account.id()), parseId(orderId)));
    }

    @GetMapping("/{orderId}/status")
    public BaseResponse<OrderState> status(@AuthenticationPrincipal Account account, @PathVariable String orderId) {
        return BaseResponse.success(orders.status(UUID.fromString(account.id()), parseId(orderId)));
    }

    @PostMapping("/{orderId}/cancel")
    public BaseResponse<OrderState> cancel(@AuthenticationPrincipal Account account, @PathVariable String orderId,
                                           @RequestBody CancelOrder request) {
        return BaseResponse.success(orders.cancel(UUID.fromString(account.id()), parseId(orderId), request));
    }

    private static UUID parseId(String value) {
        return BaseEntity.parseId(value).orElseThrow(() -> new BaseException(INVALID_CHECKOUT_REQUEST));
    }
}
