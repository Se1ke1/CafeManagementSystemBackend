package com.example.cafemanagementsystem.domains.order.payload;

import java.util.List;

/**
 * 주문 서비스에서 사용하는 DTO
 * */
public class OrderPayload {

    public record OrderList(
            List<OrderDetail> orders
    ) {}
    public record OrderDetail(
            String menuItemId,
            List<OrderOptionItem> orderOptionItems
    ) {}
    public record OrderOptionItem(

    ) {}

    public record OrderRequest() {}

    public record OrderUpdateRequest() {}
}
