package com.example.cafemanagementsystem.domains.cart.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartReplace;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartView;
import com.example.cafemanagementsystem.domains.cart.service.MemberCartService;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/app/users/cart")
@PreAuthorize("hasRole('USER')")
@RequiredArgsConstructor
public class MemberCartController {
    private final MemberCartService carts;

    @GetMapping
    public BaseResponse<CartView> get(@AuthenticationPrincipal Account account) {
        return BaseResponse.success(carts.get(UUID.fromString(account.id())));
    }

    @PutMapping
    public BaseResponse<CartView> replace(@AuthenticationPrincipal Account account, @RequestBody CartReplace request) {
        return BaseResponse.success(carts.replace(UUID.fromString(account.id()), request));
    }
}
