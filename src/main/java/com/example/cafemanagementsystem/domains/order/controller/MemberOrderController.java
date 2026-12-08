package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.CreateOrder;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderDetail;
import com.example.cafemanagementsystem.domains.order.payload.CheckoutPayload.OrderReceipt;
import com.example.cafemanagementsystem.domains.order.service.MemberCheckoutService;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.INVALID_CHECKOUT_REQUEST;
import static com.example.cafemanagementsystem.common.entity.BaseExceptionStatus.PAYMENT_DECLINED;

@RestController
@RequestMapping("/app/users/orders")
@PreAuthorize("hasRole('USER')")
@RequiredArgsConstructor
public class MemberOrderController {
    private final MemberCheckoutService checkout;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<OrderDetail> create(@AuthenticationPrincipal Account account,
                                             @RequestHeader("Idempotency-Key") String key,
                                             @RequestBody CreateOrder request, HttpSession session) {
        var result = checkout.confirm(UUID.fromString(account.id()), parseId(key), request, session);
        return BaseResponse.success(result.orElseThrow(() -> new BaseException(PAYMENT_DECLINED)));
    }

    @GetMapping("/{orderId}")
    public BaseResponse<OrderDetail> detail(@AuthenticationPrincipal Account account, @PathVariable String orderId) {
        return BaseResponse.success(checkout.detail(UUID.fromString(account.id()), parseId(orderId)));
    }

    @GetMapping("/{orderId}/receipt")
    public BaseResponse<OrderReceipt> receipt(@AuthenticationPrincipal Account account, @PathVariable String orderId) {
        return BaseResponse.success(checkout.receipt(UUID.fromString(account.id()), parseId(orderId)));
    }

    private static UUID parseId(String value) {
        return BaseEntity.parseId(value).orElseThrow(() -> new BaseException(INVALID_CHECKOUT_REQUEST));
    }
}
