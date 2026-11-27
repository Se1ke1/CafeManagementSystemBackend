package com.example.cafemanagementsystem.domains.order.payload;

import com.example.cafemanagementsystem.domains.order.entity.CafeOrder.OrderStatus;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrder.OrderType;
import com.example.cafemanagementsystem.domains.order.entity.Payment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;

public class OrderPayloads {

    // ----- 요청 -----

    /** 장바구니 한 줄 (CUS-07 ~ CUS-09) */
    public record CartItemRequest(
            @NotNull(message = "메뉴를 선택해 주세요.") Long menuId,
            @Min(value = 1, message = "수량은 1 이상이어야 합니다.") @Max(value = 99, message = "수량은 99 이하입니다.") int quantity,
            List<Long> optionItemIds
    ) {}

    /** 금액 미리보기 요청 (CUS-12 실시간 금액 계산) */
    public record QuoteRequest(
            @NotEmpty(message = "장바구니가 비어 있습니다.") @Valid List<CartItemRequest> items
    ) {}

    /** 주문 생성 요청 (CUS-02, CUS-14, CUS-15) */
    public record OrderRequest(
            @NotNull(message = "주문 방식을 선택해 주세요.") OrderType orderType,
            @NotEmpty(message = "장바구니가 비어 있습니다.") @Valid List<CartItemRequest> items,
            @NotNull(message = "결제 수단을 선택해 주세요.") Payment.Method paymentMethod
    ) {}

    public record StatusChangeRequest(@NotNull(message = "상태를 입력해 주세요.") OrderStatus status) {}

    // ----- 응답 -----

    public record QuoteLine(Long menuId, String menuName, int quantity, int unitPrice,
                            int lineAmount, String optionSummary) {}

    public record QuoteResponse(List<QuoteLine> lines, int totalAmount) {}

    public record OrderItemResponse(String menuName, int quantity, int unitPrice,
                                    int lineAmount, String optionSummary) {}

    public record OrderResponse(Long id, String orderNo, String orderType, String status,
                                int totalAmount, String paymentMethod, LocalDateTime createdAt,
                                List<OrderItemResponse> items) {}

    public record StatusResponse(String orderNo, String status, String message) {}

    public record ReceiptResponse(String storeName, String orderNo, LocalDateTime issuedAt,
                                  List<OrderItemResponse> items, int totalAmount,
                                  String paymentMethod, String approvalCode) {}
}