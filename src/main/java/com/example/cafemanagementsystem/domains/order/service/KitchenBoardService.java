package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard.KitchenItem;
import com.example.cafemanagementsystem.domains.order.payload.KitchenBoard.KitchenTicket;
import com.example.cafemanagementsystem.domains.order.repository.KitchenBoardRepository;
import com.example.cafemanagementsystem.domains.order.repository.KitchenBoardRepository.Header;
import com.example.cafemanagementsystem.domains.order.repository.KitchenBoardRepository.ItemRow;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.format.DateTimeParseException;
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

    public KitchenBoard list(KitchenStatus status, String cursor, int limit) {
        if (limit < 1 || limit > 100 || (status != null && !ACTIVE.contains(status))) {
            throw invalidQuery();
        }
        Cursor after = Cursor.parse(cursor);
        var statuses = status == null ? ACTIVE : Set.of(status);
        List<Header> headers = orders.findHeaders(statuses, after.time(), after.id(), PageRequest.of(0, limit + 1));
        if (headers.isEmpty()) {
            return new KitchenBoard(List.of(), null);
        }

        List<Header> page = headers.subList(0, Math.min(limit, headers.size()));
        Map<UUID, List<KitchenItem>> items = itemsByOrder(page.stream().map(Header::getId).toList());
        List<KitchenTicket> tickets = page.stream().map(header -> new KitchenTicket(
                header.getId(), header.getStatus(), header.getVersion(), header.getCreatedAt().toInstant(),
                header.getTotalSellAmount(), items.getOrDefault(header.getId(), List.of()))).toList();
        Header last = page.get(page.size() - 1);
        String nextCursor = headers.size() > limit ? last.getCreatedAt().toInstant() + "_" + last.getId() : null;
        return new KitchenBoard(tickets, nextCursor);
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

    private record Cursor(Timestamp time, UUID id) {
        static Cursor parse(String value) {
            if (value == null) {
                return new Cursor(null, null);
            }
            int separator = value.indexOf('_');
            if (value.length() > 72 || separator < 4 || value.charAt(4) != '-') {
                throw invalidQuery();
            }
            UUID id = BaseEntity.parseId(value.substring(separator + 1)).orElseThrow(KitchenBoardService::invalidQuery);
            try {
                return new Cursor(Timestamp.from(Instant.parse(value.substring(0, separator))), id);
            } catch (DateTimeParseException ex) {
                throw invalidQuery();
            }
        }
    }
}
