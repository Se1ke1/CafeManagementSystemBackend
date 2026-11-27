package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.domains.audit.service.AuditService;
import com.example.cafemanagementsystem.domains.menu.entity.Menu;
import com.example.cafemanagementsystem.domains.menu.entity.MenuStatus;
import com.example.cafemanagementsystem.domains.menu.entity.OptionGroup;
import com.example.cafemanagementsystem.domains.menu.entity.OptionItem;
import com.example.cafemanagementsystem.domains.menu.repository.MenuRepository;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrder;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrder.OrderStatus;
import com.example.cafemanagementsystem.domains.order.entity.CafeOrderItem;
import com.example.cafemanagementsystem.domains.order.entity.Payment;
import com.example.cafemanagementsystem.domains.order.payload.OrderPayloads.*;
import com.example.cafemanagementsystem.domains.order.repository.CafeOrderRepository;
import com.example.cafemanagementsystem.global.exception.BusinessException;
import com.example.cafemanagementsystem.global.exception.ErrorCode;
import com.example.cafemanagementsystem.global.sse.SseBroker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final String STORE_NAME = "카페 키오스크";
    private static final EnumSet<OrderStatus> ACTIVE_STATUSES =
            EnumSet.of(OrderStatus.RECEIVED, OrderStatus.PREPARING, OrderStatus.READY);

    private final MenuRepository menuRepository;
    private final CafeOrderRepository orderRepository;
    private final SseBroker sseBroker;
    private final AuditService auditService;

    /** 장바구니 한 줄을 검사하고 가격을 계산한 결과 */
    private record PricedItem(Menu menu, int quantity, int unitPrice, int lineAmount, String optionSummary) {}

    // ================= 고객용 =================

    /** CUS-12 실시간 금액 계산: 주문 전에 금액만 미리 계산합니다. */
    @Transactional(readOnly = true)
    public QuoteResponse quote(List<CartItemRequest> items) {
        List<QuoteLine> lines = new ArrayList<>();
        int total = 0;
        for (CartItemRequest item : items) {
            PricedItem p = priceItem(item);
            lines.add(new QuoteLine(p.menu().getId(), p.menu().getName(), p.quantity(),
                    p.unitPrice(), p.lineAmount(), p.optionSummary()));
            total += p.lineAmount();
        }
        return new QuoteResponse(lines, total);
    }

    /** CUS-13 ~ CUS-17: 주문 확정 + 모의 결제 + 주문번호 발급 */
    @Transactional
    public OrderResponse createOrder(OrderRequest request) {
        List<PricedItem> priced = request.items().stream().map(this::priceItem).toList();
        int total = priced.stream().mapToInt(PricedItem::lineAmount).sum();

        CafeOrder order = new CafeOrder(generateOrderNo(), request.orderType(), total);
        for (PricedItem p : priced) {
            order.addItem(new CafeOrderItem(order, p.menu(), p.menu().getName(), p.unitPrice(),
                    p.quantity(), p.lineAmount(), p.optionSummary()));
        }
        order.attachPayment(new Payment(order, request.paymentMethod(), total));
        orderRepository.save(order);

        notifyChanged(order);
        return toResponse(order);
    }

    /** CUS-19 주문 상태 조회 */
    @Transactional(readOnly = true)
    public StatusResponse getStatus(String orderNo) {
        CafeOrder order = findByOrderNo(orderNo);
        return new StatusResponse(order.getOrderNo(), order.getStatus().name(), statusMessage(order.getStatus()));
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(String orderNo) {
        return toResponse(findByOrderNo(orderNo));
    }

    /** CUS-16 영수증 발급 */
    @Transactional(readOnly = true)
    public ReceiptResponse getReceipt(String orderNo) {
        CafeOrder order = findByOrderNo(orderNo);
        Payment payment = order.getPayment();
        return new ReceiptResponse(
                STORE_NAME,
                order.getOrderNo(),
                order.getCreatedAt(),
                toItems(order),
                order.getTotalAmount(),
                payment == null ? null : payment.getMethod().name(),
                payment == null ? null : payment.getApprovalCode());
    }

    /** CUS-18 주문 취소: 고객은 접수 직후(RECEIVED) 상태에서만 취소할 수 있습니다. */
    @Transactional
    public StatusResponse cancelByCustomer(String orderNo) {
        CafeOrder order = findByOrderNo(orderNo);
        if (order.getStatus() != OrderStatus.RECEIVED) {
            throw new BusinessException(ErrorCode.CANCEL_NOT_ALLOWED);
        }
        cancel(order, "CUSTOMER");
        return new StatusResponse(order.getOrderNo(), order.getStatus().name(), statusMessage(order.getStatus()));
    }

    // ================= 직원용 =================

    /** STF-04 실시간 주문 목록: status를 주면 그 상태만, 없으면 진행 중인 주문 전체 */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersForStaff(OrderStatus status) {
        List<OrderStatus> statuses = status == null ? List.copyOf(ACTIVE_STATUSES) : List.of(status);
        return orderRepository.findByStatusInOrderByCreatedAtAsc(statuses).stream()
                .map(this::toResponse)
                .toList();
    }

    /** STF-05 주문 상세 확인 */
    @Transactional(readOnly = true)
    public OrderResponse getOrderForStaff(Long id) {
        return toResponse(findById(id));
    }

    /** STF-06 주문 상태 변경: 접수 → 제조 중 → 제조 완료 → 수령 완료 순서로만 바꿀 수 있습니다. */
    @Transactional
    public OrderResponse changeStatus(String actor, Long id, OrderStatus next) {
        CafeOrder order = findById(id);
        if (!isValidTransition(order.getStatus(), next)) {
            throw new BusinessException(ErrorCode.INVALID_STATUS_CHANGE);
        }
        order.changeStatus(next);
        auditService.record(actor, "ORDER_STATUS", "ORDER", order.getOrderNo(), order.getStatus().name());
        notifyChanged(order);
        return toResponse(order);
    }

    /** STF-07 주문 취소 처리: 제조 시작 전(접수, 제조 중)까지만 직원이 취소할 수 있습니다. */
    @Transactional
    public void cancelByStaff(String actor, Long id) {
        CafeOrder order = findById(id);
        if (order.getStatus() != OrderStatus.RECEIVED && order.getStatus() != OrderStatus.PREPARING) {
            throw new BusinessException(ErrorCode.CANCEL_NOT_ALLOWED);
        }
        cancel(order, actor);
    }

    // ================= 내부 도우미 =================

    private PricedItem priceItem(CartItemRequest item) {
        Menu menu = menuRepository.findByIdAndDeletedFalse(item.menuId())
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));
        if (menu.getStatus() == MenuStatus.HIDDEN) {
            throw new BusinessException(ErrorCode.MENU_NOT_ORDERABLE);
        }
        if (menu.getStatus() == MenuStatus.SOLD_OUT) {
            throw new BusinessException(ErrorCode.MENU_SOLD_OUT);
        }

        List<Long> selectedIds = item.optionItemIds() == null ? List.of() : item.optionItemIds();
        List<OptionItem> chosen = new ArrayList<>();
        for (Long optionId : selectedIds) {
            OptionItem found = menu.getOptionGroups().stream()
                    .flatMap(g -> g.getItems().stream())
                    .filter(o -> Objects.equals(o.getId(), optionId))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_OPTION));
            chosen.add(found);
        }

        // 옵션 규칙 검사: 필수 그룹은 하나 이상, 단일 선택 그룹은 하나만
        for (OptionGroup group : menu.getOptionGroups()) {
            long count = chosen.stream().filter(o -> o.getGroup().getId().equals(group.getId())).count();
            if (group.isRequired() && count == 0) {
                throw new BusinessException(ErrorCode.INVALID_OPTION);
            }
            if (!group.isMultiple() && count > 1) {
                throw new BusinessException(ErrorCode.INVALID_OPTION);
            }
        }

        int unitPrice = menu.getPrice() + chosen.stream().mapToInt(OptionItem::getExtraPrice).sum();
        int quantity = item.quantity();
        String summary = chosen.stream().map(OptionItem::getName).collect(Collectors.joining(", "));
        return new PricedItem(menu, quantity, unitPrice, unitPrice * quantity, summary);
    }

    /** 주문번호 예: 20261124-0001 (하루 단위로 1번부터 증가) */
    private synchronized String generateOrderNo() {
        LocalDate today = LocalDate.now();
        long seq = orderRepository.countByCreatedAtGreaterThanEqual(today.atStartOfDay()) + 1;
        return today.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + String.format("%04d", seq);
    }

    private void cancel(CafeOrder order, String actor) {
        order.changeStatus(OrderStatus.CANCELLED);
        Payment payment = order.getPayment();
        if (payment != null && payment.getStatus() == Payment.Status.APPROVED) {
            payment.refund();   // 모의 환불
        }
        auditService.record(actor, "ORDER_CANCEL", "ORDER", order.getOrderNo(), "주문 취소");
        notifyChanged(order);
    }

    private boolean isValidTransition(OrderStatus current, OrderStatus next) {
        return switch (current) {
            case RECEIVED -> next == OrderStatus.PREPARING;
            case PREPARING -> next == OrderStatus.READY;
            case READY -> next == OrderStatus.COMPLETED;
            default -> false;
        };
    }

    /** SYS-03 / CUS-20: 직원 목록과 해당 고객 화면에 상태 변경을 알립니다. */
     private void notifyChanged(CafeOrder order) {
        String orderNo = order.getOrderNo();
        String status = order.getStatus().name();
        sseBroker.publishAfterCommit("orders", orderNo);
        sseBroker.publishAfterCommit("order:" + orderNo, status);
    }

    private String statusMessage(OrderStatus status) {
        return switch (status) {
            case RECEIVED -> "주문이 접수되었습니다.";
            case PREPARING -> "음료를 만들고 있습니다.";
            case READY -> "제조가 완료되었습니다. 주문번호를 불러 주세요.";
            case COMPLETED -> "수령이 완료되었습니다. 감사합니다.";
            case CANCELLED -> "주문이 취소되었습니다.";
        };
    }

    private CafeOrder findByOrderNo(String orderNo) {
        return orderRepository.findByOrderNo(orderNo)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
    }

    private CafeOrder findById(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND));
    }

    private List<OrderItemResponse> toItems(CafeOrder order) {
        return order.getItems().stream()
                .map(i -> new OrderItemResponse(i.getMenuName(), i.getQuantity(), i.getUnitPrice(),
                        i.getLineAmount(), i.getOptionSummary()))
                .toList();
    }

    private OrderResponse toResponse(CafeOrder order) {
        Payment payment = order.getPayment();
        return new OrderResponse(
                order.getId(),
                order.getOrderNo(),
                order.getOrderType().name(),
                order.getStatus().name(),
                order.getTotalAmount(),
                payment == null ? null : payment.getMethod().name(),
                order.getCreatedAt(),
                toItems(order));
    }
}