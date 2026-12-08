package com.example.cafemanagementsystem.domains.order.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PriceQuote;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.QuoteRequest;
import com.example.cafemanagementsystem.domains.order.service.OrderQuoteService;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class OrderQuoteController {
    private final OrderQuoteService quotes;

    @PostMapping("/app/orders/quote")
    public BaseResponse<PriceQuote> quote(@RequestBody QuoteRequest request, @AuthenticationPrincipal Account account,
                                          HttpSession session) {
        return BaseResponse.success(quotes.quote(request, account, session));
    }
}
