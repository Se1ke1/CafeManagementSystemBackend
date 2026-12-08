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
import com.example.cafemanagementsystem.domains.order.service.CheckoutOwner;
import com.example.cafemanagementsystem.domains.order.service.CustomerCheckoutService;
import com.example.cafemanagementsystem.domains.order.service.CustomerOrderService;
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
@RequestMapping("/app")
@PreAuthorize("hasAnyRole('GUEST', 'USER')")
@RequiredArgsConstructor
public class CustomerOrderController {
    private final CustomerCheckoutService checkout;
    private final CustomerOrderService orders;
    private final OrderStreams streams;

    @GetMapping(value = "/users/orders/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("hasRole('USER')")
    public ResponseEntity<SseEmitter> historyStream(@AuthenticationPrincipal Account account, HttpSession session) throws IOException {
        return streams.open(account, null, session);
    }

    @GetMapping(value = {"/users/orders/{orderId}/stream", "/kiosk/orders/{orderId}/stream"},
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> stream(@AuthenticationPrincipal Account account, @PathVariable String orderId,
                                             HttpSession session) throws IOException {
        UUID id = parseId(orderId);
        orders.status(CheckoutOwner.from(account, session), id);
        return streams.open(account, id, session);
    }

    @PostMapping({"/users/orders", "/kiosk/orders"})
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<OrderDetail> create(@AuthenticationPrincipal Account account,
                                             @RequestHeader("Idempotency-Key") String key,
                                             @RequestHeader(value = CheckoutOwner.EXPECTED_MEMBER_HEADER, required = false) String expectedMemberId,
                                             @RequestBody CreateOrder request, HttpSession session) {
        UUID requestKey = parseId(key);
        // Resolve the owner inside the lock: a handoff may have invalidated the waiting request's session.
        synchronized (CheckoutOwner.sessionMutex(session)) {
            var owner = CheckoutOwner.from(account, session, expectedMemberId);
            var result = checkout.confirm(owner, requestKey, request, session);
            return BaseResponse.success(result.orElseThrow(() -> new BaseException(PAYMENT_DECLINED)));
        }
    }

    @GetMapping("/users/orders")
    @PreAuthorize("hasRole('USER')")
    public BaseResponse<OrderHistory> history(@AuthenticationPrincipal Account account,
                                              @RequestParam(required = false) String cursor,
                                              @RequestParam(required = false) String limit) {
        return BaseResponse.success(orders.history(UUID.fromString(account.id()), cursor, limit));
    }

    @GetMapping({"/users/orders/{orderId}", "/kiosk/orders/{orderId}"})
    public BaseResponse<OrderDetail> detail(@AuthenticationPrincipal Account account, @PathVariable String orderId, HttpSession session) {
        return BaseResponse.success(orders.detail(CheckoutOwner.from(account, session), parseId(orderId)));
    }

    @GetMapping({"/users/orders/{orderId}/receipt", "/kiosk/orders/{orderId}/receipt"})
    public BaseResponse<OrderReceipt> receipt(@AuthenticationPrincipal Account account, @PathVariable String orderId, HttpSession session) {
        return BaseResponse.success(orders.receipt(CheckoutOwner.from(account, session), parseId(orderId)));
    }

    @GetMapping({"/users/orders/{orderId}/status", "/kiosk/orders/{orderId}/status"})
    public BaseResponse<OrderState> status(@AuthenticationPrincipal Account account, @PathVariable String orderId, HttpSession session) {
        return BaseResponse.success(orders.status(CheckoutOwner.from(account, session), parseId(orderId)));
    }

    @PostMapping({"/users/orders/{orderId}/cancel", "/kiosk/orders/{orderId}/cancel"})
    public BaseResponse<OrderState> cancel(@AuthenticationPrincipal Account account, @PathVariable String orderId,
                                           @RequestBody CancelOrder request, HttpSession session) {
        return BaseResponse.success(orders.cancel(CheckoutOwner.from(account, session), parseId(orderId), request));
    }

    private static UUID parseId(String value) {
        return BaseEntity.parseId(value).orElseThrow(() -> new BaseException(INVALID_CHECKOUT_REQUEST));
    }
}
