package com.example.cafemanagementsystem.domains.order.payload;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.PricedLine;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.entity.Order;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

public final class CheckoutPayload {
    private static final Pattern PHONE = Pattern.compile("\\+[1-9][0-9]{7,14}");

    private CheckoutPayload() {}

    public enum OrderType { DINE_IN, TAKE_OUT }
    public enum PaymentMethod { DEBIT_CARD, CREDIT_CARD, MOBILE_PAY }
    public enum PaymentProvider { KAKAO_PAY, TOSS_PAY }
    public enum NotificationChannel { ORDER_NUMBER, SMS, KAKAO_ALIMTALK }
    public enum MockResult { APPROVED, DECLINED }

    public record PaymentSelection(PaymentMethod method,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) PaymentProvider provider) {
        private static PaymentSelection read(JsonNode node) {
            PaymentMethod method = enumValue(node, "method", PaymentMethod.class);
            if (method == PaymentMethod.MOBILE_PAY) {
                allowFields(node, "method", "provider");
                return new PaymentSelection(method, enumValue(node, "provider", PaymentProvider.class));
            }
            allowFields(node, "method");
            return new PaymentSelection(method, null);
        }
    }

    public record NotificationChoice(NotificationChannel channel, String phoneNumber) {
        private static NotificationChoice read(JsonNode node) {
            NotificationChannel channel = enumValue(node, "channel", NotificationChannel.class);
            if (channel == NotificationChannel.ORDER_NUMBER) {
                allowFields(node, "channel");
                return new NotificationChoice(channel, null);
            }
            allowFields(node, "channel", "phoneNumber");
            String number = text(node, "phoneNumber");
            if (!PHONE.matcher(number).matches()) throw invalidInput();
            return new NotificationChoice(channel, number);
        }
    }

    public record CreateOrder(UUID quoteId, OrderType orderType, PaymentSelection payment,
                              NotificationChoice notification, MockResult mockResult) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CreateOrder read(JsonNode node) {
            allowFields(node, "quoteId", "orderType", "payment", "notification", "mockResult");
            UUID quoteId = BaseEntity.parseId(text(node, "quoteId")).orElseThrow(CheckoutPayload::invalidInput);
            return new CreateOrder(quoteId, enumValue(node, "orderType", OrderType.class),
                    PaymentSelection.read(node.path("payment")), NotificationChoice.read(node.path("notification")),
                    node.has("mockResult") ? enumValue(node, "mockResult", MockResult.class) : MockResult.APPROVED);
        }
    }

    private static void allowFields(JsonNode node, String... allowed) {
        if (!node.isObject() || !List.of(allowed).containsAll(node.propertyNames())) throw invalidInput();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isString()) throw invalidInput();
        return value.asString();
    }

    private static <T extends Enum<T>> T enumValue(JsonNode node, String field, Class<T> type) {
        return Enum.valueOf(type, text(node, field));
    }

    private static IllegalArgumentException invalidInput() {
        return new IllegalArgumentException("Invalid checkout request");
    }

    public record PaymentView(UUID id, PaymentSelection selection, String status, long amount,
                              Instant paidAt, Instant refundedAt) {}

    public record OrderDetail(UUID id, String orderNo, OrderType orderType, KitchenStatus status, long version,
                              Instant createdAt, Instant updatedAt, List<PricedLine> items, long totalBaseAmount,
                              long totalSellAmount, PaymentView payment, NotificationChannel notificationChannel) implements KitchenBoard.Detail {}

    public record OrderReceipt(UUID receiptId, Instant issuedAt, OrderDetail order) {}

    public record OrderSummary(UUID id, String orderNo, OrderType orderType, KitchenStatus status, long version,
                               Instant createdAt, Instant updatedAt, List<PricedLine> items,
                               long totalBaseAmount, long totalSellAmount) {
        public static OrderSummary from(OrderDetail detail) {
            return new OrderSummary(detail.id(), detail.orderNo(), detail.orderType(), detail.status(), detail.version(),
                    detail.createdAt(), detail.updatedAt(), detail.items(), detail.totalBaseAmount(), detail.totalSellAmount());
        }
    }

    public record OrderHistory(List<OrderSummary> items, String nextCursor) {}

    public record OrderState(UUID orderId, String orderNo, KitchenStatus status, long version, Instant updatedAt, String message) {
        public static OrderState from(UUID id, KitchenStatus status, long version, Instant updatedAt) {
            String message = switch (status) {
                case RECEIVED -> "주문이 접수되었습니다.";
                case PREPARING -> "제조를 시작했습니다.";
                case READY -> "주문한 메뉴가 준비되었습니다.";
                case COMPLETED -> "수령이 완료되었습니다.";
                case CANCELLED -> "주문이 취소되었습니다.";
            };
            return new OrderState(id, Order.displayNumber(id), status, version, updatedAt, message);
        }
    }

    public record CancelOrder(long expectedVersion, String reason) {
        @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
        static CancelOrder read(JsonNode node) {
            allowFields(node, "expectedVersion", "reason");
            JsonNode version = node.path("expectedVersion");
            if (!version.isIntegralNumber() || !version.canConvertToLong()
                    || version.longValue() < 1 || version.longValue() > 9_007_199_254_740_991L) throw invalidInput();
            String reason = node.has("reason") ? text(node, "reason") : null;
            if (reason != null && (reason.isBlank() || reason.codePointCount(0, reason.length()) > 200)) throw invalidInput();
            return new CancelOrder(version.longValue(), reason);
        }
    }
}
