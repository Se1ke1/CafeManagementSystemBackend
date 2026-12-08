package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenOrderState;
import com.example.cafemanagementsystem.domains.order.service.KitchenOrderService;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:customer-checkout;MODE=MySQL;NON_KEYWORDS=USER",
        "spring.jpa.defer-datasource-initialization=true", "spring.sql.init.mode=always",
        "spring.sql.init.data-locations=file:./db/samples/catalog-local.sql"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class MemberOrderHistoryHttpTests {
    private static final String ORDERS = "/app/users/orders";
    private static final String LATTE = "00000000-0000-4000-8000-000000000010";
    private static final List<String> OPTIONS = List.of("00000000-0000-4000-8000-000000000031",
            "00000000-0000-4000-8000-000000000032", "00000000-0000-4000-8000-000000000033");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired TransactionTemplate transactions;
    @Autowired KitchenOrderService kitchen;
    private User owner;
    private MockHttpSession member;

    @Test
    void streamsRouteOnlyCommittedChangesToStaffTheOwnerAndTheSpecificOrder() throws Exception {
        String board = "/app/manager/orders";
        var employee = session(newUser(Role.EMPLOYEE));
        var other = session(newUser(Role.USER));
        var staffStream = stream(employee, board + "/stream");
        var historyStream = stream(member, ORDERS + "/stream");
        var foreignHistory = stream(other, ORDERS + "/stream");
        var order = approve(member);
        String id = order.path("id").asString();
        String receiptStreamPath = ORDERS + "/" + id + "/stream";
        await().atMost(Duration.ofSeconds(4)).untilAsserted(() -> {
            for (var result : List.of(staffStream, historyStream)) {
                var matching = frames(result).stream().filter(e -> id.equals(e.path("orderId").asString())).findFirst();
                assertThat(matching).isPresent();
                var event = matching.get();
                assertThat(event.path("orderNo")).isEqualTo(order.path("orderNo"));
                assertThat(event.path("status").asString()).isEqualTo("RECEIVED");
                assertThat(event.path("version").asLong()).isEqualTo(1);
                assertThat(event.path("occurredAt").isString()).isTrue();
                assertThat(event.size()).isEqualTo(5);
            }
        });
        var receiptStream = stream(member, receiptStreamPath);
        assertThat(data(mvc.perform(get(board + "/" + id).session(employee)).andExpect(status().isOk()))).isEqualTo(order);
        mvc.perform(get(board + "/" + id).session(member)).andExpect(status().isForbidden());
        mvc.perform(get(board + "/" + UUID.randomUUID()).session(employee)).andExpect(status().isNotFound());
        mvc.perform(get(board + "/stream").session(member).accept(MediaType.TEXT_EVENT_STREAM)).andExpect(status().isForbidden());
        mvc.perform(get(ORDERS + "/stream").accept(MediaType.TEXT_EVENT_STREAM)).andExpect(status().isUnauthorized());
        mvc.perform(get(receiptStreamPath).session(other).accept(MediaType.TEXT_EVENT_STREAM)).andExpect(status().isNotFound());
        transactions.executeWithoutResult(tx -> {
            kitchen.advance(UUID.fromString(id), new KitchenOrderState.Advance(1L, KitchenStatus.PREPARING));
            tx.setRollbackOnly();
        });
        var second = approve(member);
        cancel(member, id, Map.of("expectedVersion", 1)).andExpect(status().isOk());
        await().atMost(Duration.ofSeconds(4)).untilAsserted(() -> {
            for (var result : List.of(staffStream, historyStream, receiptStream)) {
                assertThat(frames(result)).anyMatch(e -> id.equals(e.path("orderId").asString())
                        && "CANCELLED".equals(e.path("status").asString()) && e.path("version").asInt() == 2);
                assertThat(frames(result)).noneMatch(e -> id.equals(e.path("orderId").asString())
                        && "PREPARING".equals(e.path("status").asString()));
            }
        });
        assertThat(frames(receiptStream)).noneMatch(e -> e.path("orderId").equals(second.path("id")));
        assertThat(frames(foreignHistory)).isEmpty();
        employee.invalidate();
        member.invalidate();
        other.invalidate();
    }

    @Test
    void loggingOutOrDisablingAnAccountClosesItsExistingStreamsBeforeAnotherOrderIsSent() throws Exception {
        var employee = newUser(Role.EMPLOYEE);
        var staffStream = subscribe(session(employee), "/app/manager/orders/stream");
        var memberStream = subscribe(member, ORDERS + "/stream");
        member.invalidate();
        employee.deactivate();
        users.saveAndFlush(employee);
        var placed = approve(session(owner));
        for (var subscription : List.of(staffStream, memberStream)) {
            assertThat(subscription.getAsyncResult(4000)).isNull();
            assertThat(frames(subscription.getResponse())).noneMatch(e -> e.path("orderId").equals(placed.path("id")));
        }
    }

    private MockHttpServletResponse stream(MockHttpSession session, String path) throws Exception {
        return subscribe(session, path).getResponse();
    }

    private MvcResult subscribe(MockHttpSession session, String path) throws Exception {
        return mvc.perform(get(path).session(session).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk()).andExpect(request().asyncStarted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-transform")))
                .andExpect(header().string("X-Accel-Buffering", "no")).andReturn();
    }

    private List<JsonNode> frames(MockHttpServletResponse response) throws Exception {
        String text = response.getContentAsString(StandardCharsets.UTF_8);
        int end = text.lastIndexOf("\n\n");
        if (end < 0) return List.of();
        return Arrays.stream(text.substring(0, end).split("\n\n"))
                .filter(frame -> frame.startsWith("event:order-changed\n"))
                .flatMap(String::lines).filter(line -> line.startsWith("data:"))
                .map(line -> json.readTree(line.substring(5))).toList();
    }

    @BeforeEach
    void newMember() {
        owner = newUser(Role.USER);
        member = session(owner);
    }

    @Test
    void nextPageSkipsNewInsertionsAndKeepsEveryOrderWithTheSameTimestamp() throws Exception {
        history(member, null, 1).andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.nextCursor").isEmpty());
        String first = approve(member).path("id").asString();
        String second = approve(member).path("id").asString();
        String old = approve(member).path("id").asString();
        Instant tied = Instant.parse("2026-01-02T12:00:00.305Z");
        orderedAt(first, tied);
        orderedAt(second, tied);
        orderedAt(old, tied.minusMillis(1));

        var page1 = data(history(member, null, 1).andExpect(status().isOk()));
        approve(member);
        var page2 = data(history(member, page1.path("nextCursor").asString(), 1).andExpect(status().isOk()));
        var page3 = data(history(member, page2.path("nextCursor").asString(), 1).andExpect(status().isOk()));
        assertThat(List.of(page1.at("/items/0/id").asString(), page2.at("/items/0/id").asString()))
                .containsExactlyInAnyOrder(first, second);
        assertThat(page3.path("items").size()).isEqualTo(1);
        assertThat(page3.at("/items/0/id").asString()).isEqualTo(old);
        assertThat(page3.path("nextCursor").isNull()).isTrue();
    }

    @Test
    void ownershipAndCsrfProtectHistoryStatusAndCancellation() throws Exception {
        String owned = approve(member).path("id").asString();
        var other = session(newUser(Role.USER));
        var foreignOrder = approve(other);
        history(other, null, 100).andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(foreignOrder.path("id").asString()));
        readState(other, owned).andExpect(status().isNotFound());
        cancel(other, owned, Map.of("expectedVersion", 1)).andExpect(status().isNotFound());
        var guest = new MockHttpSession();
        history(guest, null, 10).andExpect(status().isUnauthorized());
        readState(guest, owned).andExpect(status().isUnauthorized());
        cancel(guest, owned, Map.of("expectedVersion", 1)).andExpect(status().isUnauthorized());
        history(session(newUser(Role.EMPLOYEE)), null, 10).andExpect(status().isForbidden());
        mvc.perform(post(ORDERS + "/" + owned + "/cancel").session(member)
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":1}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("CSRF_INVALID"));
        readState(member, owned).andExpect(jsonPath("$.data.status").value("RECEIVED"));
    }

    @Test
    void newSessionCanOpenReceiptAndCancelWithTheOriginalPricesAndReceiptNumber() throws Exception {
        var placed = approve(member);
        String id = placed.path("id").asString();
        member.invalidate();
        var nextLogin = session(owner);
        var summary = data(history(nextLogin, null, 20).andExpect(status().isOk())).at("/items/0");
        assertThat(summary.path("id").asString()).isEqualTo(id);
        assertThat(summary.path("items")).isEqualTo(placed.path("items"));
        assertThat(summary.path("totalSellAmount").asLong()).isEqualTo(10600);
        assertThat(summary.path("totalBaseAmount").asLong()).isEqualTo(12000);
        assertThat(summary.has("payment")).isFalse();
        var before = receipt(nextLogin, id);
        assertThat(before.path("order")).isEqualTo(placed);
        var state = data(readState(nextLogin, id).andExpect(status().isOk()));
        assertThat(state.path("orderNo")).isEqualTo(summary.path("orderNo"));
        assertThat(state.path("orderId").asString()).isEqualTo(id);
        assertThat(state.path("version").asLong()).isEqualTo(1);
        assertThat(state.path("updatedAt")).isEqualTo(before.at("/order/updatedAt"));
        assertThat(state.path("message").asString()).isNotBlank();
        var cancelled = data(cancel(nextLogin, id, Map.of("expectedVersion", 1, "reason", "주문 변경"))
                .andExpect(status().isOk()));
        assertThat(cancelled.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("version").asLong()).isEqualTo(2);
        assertThat(data(readState(nextLogin, id))).isEqualTo(cancelled);
        var after = receipt(nextLogin, id);
        assertThat(after.path("receiptId")).isEqualTo(before.path("receiptId"));
        assertThat(after.path("issuedAt")).isEqualTo(before.path("issuedAt"));
        assertThat(after.at("/order/items")).isEqualTo(placed.path("items"));
        assertThat(after.at("/order/payment/id")).isEqualTo(placed.at("/payment/id"));
        assertThat(after.at("/order/payment/status").asString()).isEqualTo("REFUNDED");
        assertThat(after.at("/order/payment/amount")).isEqualTo(placed.path("totalSellAmount"));
        assertThat(after.at("/order/updatedAt")).isEqualTo(cancelled.path("updatedAt"));
        assertThat(Instant.parse(after.at("/order/payment/refundedAt").asString()))
                .isAfterOrEqualTo(Instant.parse(before.at("/order/payment/paidAt").asString()));
        assertThat(after.at("/order/status")).isEqualTo(cancelled.path("status"));
        history(nextLogin, null, 20).andExpect(jsonPath("$.data.items[0].status").value("CANCELLED"));
        cancel(nextLogin, id, Map.of("expectedVersion", 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        cancel(nextLogin, id, Map.of("expectedVersion", 2)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
        assertThat(receipt(nextLogin, id)).isEqualTo(after);
    }

    @Test
    void badPaginationAndInvalidCancellationLeaveTheOrderPaid() throws Exception {
        String id = approve(member).path("id").asString();
        history(member, null, 0).andExpect(status().isBadRequest());
        history(member, null, 101).andExpect(status().isBadRequest());
        history(member, "not-a-cursor", 1).andExpect(status().isBadRequest());
        for (String invalid : List.of("{}", "{\"expectedVersion\":0}", "{\"expectedVersion\":1.5}",
                "{\"expectedVersion\":1,\"reason\":\"\"}", "{\"expectedVersion\":1,\"reason\":null}",
                "{\"expectedVersion\":1,\"price\":0}")) {
            mvc.perform(post(ORDERS + "/" + id + "/cancel").session(member).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(invalid)).andExpect(status().isBadRequest());
        }
        var staff = session(newUser(Role.EMPLOYEE));
        prepare(staff, id).andExpect(status().isOk());
        cancel(member, id, Map.of("expectedVersion", 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        cancel(member, id, Map.of("expectedVersion", 2)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
        assertThat(receipt(member, id).at("/order/payment/status").asString()).isEqualTo("PAID");
    }

    @Test
    void memberCheckoutMovesThroughStaffBoardAndCompletesOnTheOriginalPaidReceipt() throws Exception {
        var placed = approve(member);
        String id = placed.path("id").asString();
        var originalReceipt = receipt(member, id);
        var staff = session(newUser(Role.EMPLOYEE));
        var stages = List.of("RECEIVED", "PREPARING", "READY", "COMPLETED");
        for (int i = 0; i < stages.size(); i++) {
            String stage = stages.get(i);
            int version = i + 1;
            if (i > 0) {
                advance(staff, id, stage, i).andExpect(status().isOk())
                        .andExpect(jsonPath("$.data.version").value(version))
                        .andExpect(jsonPath("$.data.status").value(stage));
                cancel(member, id, Map.of("expectedVersion", version)).andExpect(status().isConflict())
                        .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
            }
            var board = data(mvc.perform(get("/app/manager/orders").session(staff).param("limit", "100"))
                    .andExpect(status().isOk()));
            var ticket = board.path("items").valueStream().filter(row -> row.path("id").asString().equals(id)).findFirst();
            if (stage.equals("COMPLETED")) {
                assertThat(ticket).isEmpty();
            } else {
                var active = ticket.orElseThrow();
                assertThat(active.path("status").asString()).isEqualTo(stage);
                assertThat(active.path("version").asInt()).isEqualTo(version);
                assertThat(active.path("totalSellAmount")).isEqualTo(placed.path("totalSellAmount"));
                assertThat(active.at("/items/0/menuName")).isEqualTo(placed.at("/items/0/menuName"));
                assertThat(active.at("/items/0/quantity").asInt()).isEqualTo(2);
                assertThat(active.at("/items/0/optionSummary").asString()).contains("차갑게", "귀리 우유", "샷 추가");
            }
            var state = data(readState(member, id).andExpect(status().isOk()));
            var summary = data(history(member, null, 20).andExpect(status().isOk())).at("/items/0");
            var current = receipt(member, id);
            assertThat(state.path("status").asString()).isEqualTo(stage);
            assertThat(state.path("version").asInt()).isEqualTo(version);
            assertThat(summary.path("id").asString()).isEqualTo(id);
            for (String field : List.of("status", "version", "updatedAt", "orderNo")) {
                assertThat(summary.path(field)).isEqualTo(state.path(field));
                assertThat(current.path("order").path(field)).isEqualTo(state.path(field));
            }
            assertThat(current.path("receiptId")).isEqualTo(originalReceipt.path("receiptId"));
            assertThat(current.path("issuedAt")).isEqualTo(originalReceipt.path("issuedAt"));
            assertThat(current.at("/order/items")).isEqualTo(placed.path("items"));
            assertThat(current.at("/order/payment")).isEqualTo(placed.path("payment"));
        }
    }

    @Test
    void customerCancellationAndKitchenPreparationShareOneVersionAndOnePaymentOutcome() throws Exception {
        String id = approve(member).path("id").asString();
        var staff = session(newUser(Role.EMPLOYEE));
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var customer = pool.submit(() -> {
                ready.countDown();
                assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                return cancel(member, id, Map.of("expectedVersion", 1)).andReturn().getResponse().getStatus();
            });
            var kitchen = pool.submit(() -> {
                ready.countDown();
                assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
                return prepare(staff, id).andReturn().getResponse().getStatus();
            });
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            int cancelStatus = customer.get(15, TimeUnit.SECONDS);
            assertThat(List.of(cancelStatus, kitchen.get(15, TimeUnit.SECONDS))).containsExactlyInAnyOrder(200, 409);
            var receipt = receipt(member, id);
            assertThat(receipt.at("/order/version").asLong()).isEqualTo(2);
            assertThat(receipt.at("/order/status").asString()).isEqualTo(cancelStatus == 200 ? "CANCELLED" : "PREPARING");
            assertThat(receipt.at("/order/payment/status").asString()).isEqualTo(cancelStatus == 200 ? "REFUNDED" : "PAID");
            assertThat(receipt.at("/order/payment/refundedAt").isNull()).isEqualTo(cancelStatus != 200);
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    private User newUser(Role role) {
        return users.save(new User(UUID.randomUUID().toString(), "unused", "회원", role));
    }

    private MockHttpSession session(User user) {
        var result = new MockHttpSession();
        result.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return result;
    }

    private void orderedAt(String id, Instant instant) {
        var time = Timestamp.from(instant);
        var uuid = UUID.fromString(id);
        db.update("update checkout_attempt set paid_at = ? where order_id = ?", time, uuid);
        db.update("update \"order\" set created_at = ?, updated_at = ? where id = ?", time, time, uuid);
    }

    private JsonNode approve(MockHttpSession login) throws Exception {
        var items = List.of(Map.of("menuId", LATTE, "quantity", 2, "optionItemIds", OPTIONS));
        var quote = data(mvc.perform(post("/app/orders/quote").session(login).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("items", items))))
                .andExpect(status().isOk()));
        var body = Map.of("quoteId", quote.path("quoteId").asString(), "orderType", "DINE_IN",
                "payment", Map.of("method", "CREDIT_CARD"), "notification", Map.of("channel", "ORDER_NUMBER"));
        return data(mvc.perform(post(ORDERS).session(login).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID().toString()).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated()));
    }

    private ResultActions history(MockHttpSession login, String cursor, int limit) throws Exception {
        var req = get(ORDERS).session(login).param("limit", String.valueOf(limit));
        if (cursor != null) req.param("cursor", cursor);
        return mvc.perform(req);
    }

    private ResultActions readState(MockHttpSession login, String id) throws Exception {
        return mvc.perform(get(ORDERS + "/" + id + "/status").session(login));
    }

    private JsonNode receipt(MockHttpSession login, String id) throws Exception {
        return data(mvc.perform(get(ORDERS + "/" + id + "/receipt").session(login)).andExpect(status().isOk()));
    }

    private ResultActions cancel(MockHttpSession login, String id, Object body) throws Exception {
        return mvc.perform(post(ORDERS + "/" + id + "/cancel").session(login).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private ResultActions prepare(MockHttpSession staff, String id) throws Exception {
        return advance(staff, id, "PREPARING", 1);
    }

    private ResultActions advance(MockHttpSession staff, String id, String next, int version) throws Exception {
        return mvc.perform(patch("/app/manager/orders/" + id + "/status").session(staff).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("status", next, "expectedVersion", version))));
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }
}
