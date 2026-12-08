package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard.KitchenItem;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard.KitchenTicket;
import com.example.cafemanagementsystem.domains.order.repository.KitchenBoardRepository;
import com.example.cafemanagementsystem.domains.order.repository.CheckoutStore;
import com.example.cafemanagementsystem.domains.order.repository.KitchenBoardRepository.Header;
import com.example.cafemanagementsystem.domains.order.repository.KitchenBoardRepository.ItemRow;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class KitchenBoardService {
    private static final Set<KitchenStatus> ACTIVE = Set.of(KitchenStatus.RECEIVED, KitchenStatus.PREPARING, KitchenStatus.READY);

    private final KitchenBoardRepository orders;
    private final CheckoutStore checkout;

    public KitchenBoard.Detail detail(UUID id) {
        var paid = checkout.kitchenDetail(id);
        if (paid.isPresent()) return paid.get();
        // Pre-checkout tickets have kitchen lines, but no payment or priced option snapshot.
        var header = orders.findHeader(id).orElseThrow(() -> new BaseException(BaseExceptionStatus.ORDER_NOT_FOUND));
        return ticket(header, itemsByOrder(List.of(id)));
    }

    public KitchenBoard list(KitchenStatus status, String cursor, int limit) {
        if (limit < 1 || limit > 100 || (status != null && !ACTIVE.contains(status))) {
            throw invalidQuery();
        }
        OrderCursor after = OrderCursor.parse(cursor, BaseExceptionStatus.INVALID_KITCHEN_QUERY);
        var statuses = status == null ? ACTIVE : Set.of(status);
        List<Header> headers = orders.findHeaders(statuses, after.time(), after.id(), PageRequest.of(0, limit + 1));
        if (headers.isEmpty()) {
            return new KitchenBoard(List.of(), null);
        }

        List<Header> page = headers.subList(0, Math.min(limit, headers.size()));
        Map<UUID, List<KitchenItem>> items = itemsByOrder(page.stream().map(Header::getId).toList());
        List<KitchenTicket> tickets = page.stream().map(header -> ticket(header, items)).toList();
        Header last = page.get(page.size() - 1);
        String nextCursor = headers.size() > limit ? OrderCursor.encode(last.getCreatedAt().toInstant(), last.getId()) : null;
        return new KitchenBoard(tickets, nextCursor);
    }

    private KitchenTicket ticket(Header header, Map<UUID, List<KitchenItem>> items) {
        return new KitchenTicket(header.getId(), header.getStatus(), header.getVersion(), header.getCreatedAt().toInstant(),
                header.getTotalSellAmount(), items.getOrDefault(header.getId(), List.of()));
    }

    private Map<UUID, List<KitchenItem>> itemsByOrder(List<UUID> orderIds) {
        Map<UUID, List<ItemRow>> byLine = orders.findItems(orderIds).stream()
                .collect(Collectors.groupingBy(ItemRow::getItemId, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, List<KitchenItem>> byOrder = new HashMap<>();
        for (List<ItemRow> rows : byLine.values()) {
            ItemRow line = rows.get(0);
            String options = rows.stream().map(ItemRow::getOptionName).filter(Objects::nonNull)
                    .collect(Collectors.joining(", "));
            KitchenItem item = new KitchenItem(line.getMenuName(), line.getQuantity(), options.isEmpty() ? null : options);
            byOrder.computeIfAbsent(line.getOrderId(), ignored -> new ArrayList<>()).add(item);
        }
        return byOrder;
    }

    private static BaseException invalidQuery() {
        return new BaseException(BaseExceptionStatus.INVALID_KITCHEN_QUERY);
    }

}
