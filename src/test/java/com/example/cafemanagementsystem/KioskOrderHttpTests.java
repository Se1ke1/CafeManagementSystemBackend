package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.order.entity.KitchenStatus;
import com.example.cafemanagementsystem.domains.order.payload.KitchenOrderState;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
import com.example.cafemanagementsystem.domains.order.service.KitchenOrderService;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.WebUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:kiosk-orders;MODE=MySQL;NON_KEYWORDS=USER",
        "spring.jpa.defer-datasource-initialization=true", "spring.sql.init.mode=always",
        "spring.sql.init.data-locations=file:./db/samples/catalog-local.sql", "cafe.kiosk.key=kiosk-test-device"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class KioskOrderHttpTests {
    private static final String KIOSK = "/app/kiosk/orders";
    private static final String KITCHEN = "/app/manager/orders";
    private static final String KEY_HEADER = "X-Kiosk-Key";
    private static final String DEVICE = "kiosk-test-device";
    private static final String EXPECTED_MEMBER = "X-Expected-Member-Id";
    private static final String LATTE = "00000000-0000-4000-8000-000000000010";
    private static final String COLD = "00000000-0000-4000-8000-000000000031";
    private static final String OAT = "00000000-0000-4000-8000-000000000032";
    private static final String SHOT = "00000000-0000-4000-8000-000000000033";
    private static final String COOKIE = "00000000-0000-4000-8000-000000000012";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired OrderRepository orders;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate db;
    @Autowired KitchenOrderService kitchen;
    @Autowired TransactionTemplate transactions;
    private final MockHttpSession guest = new MockHttpSession();

    @Test
    void guestPaysTheMenuQuoteAndTracksStaffPreparationOnTheOriginalReceiptAndStream() throws Exception {
        var staff = signIn(Role.EMPLOYEE);
        var kitchenUpdates = subscribe(get(KITCHEN + "/stream").session(staff));
        long initialAccounts = users.count();
        mvc.perform(get("/app/me").session(guest)).andExpect(jsonPath("$.data.role").value("GUEST"));
        var menu = data(mvc.perform(get("/app/menu/" + LATTE).session(guest)).andExpect(status().isOk()));
        assertThat(menu.path("name").asString()).isEqualTo("카페라테");
        var choices = menu.path("optionGroups").valueStream()
                .flatMap(group -> group.path("items").valueStream()).map(choice -> choice.path("id").asString()).toList();
        assertThat(choices).contains(COLD, OAT, SHOT);
        var quoted = quote(guest);
        var created = data(pay(guest, UUID.randomUUID(), payment(quoted, "APPROVED")).andExpect(status().isCreated()));
        String id = created.path("id").asString();
        assertThat(created.path("items")).isEqualTo(quoted.path("items"));
        assertThat(created.at("/payment/amount").asLong()).isEqualTo(13400);
        assertThat(created.at("/totalBaseAmount").asLong()).isEqualTo(15000);
        assertThat(created.at("/payment/status").asString()).isEqualTo("PAID");
        assertThat(users.count()).isEqualTo(initialAccounts);
        assertEvent(kitchenUpdates, created, "RECEIVED", 1);
        assertThat(data(mvc.perform(get(KITCHEN + "/" + id).session(staff)).andExpect(status().isOk()))).isEqualTo(created);
        var board = data(mvc.perform(get(KITCHEN).session(staff)).andExpect(status().isOk()));
        var ticket = board.path("items").valueStream().filter(item -> id.equals(item.path("id").asString())).findFirst().orElseThrow();
        assertThat(ticket.at("/items/0/menuName").asString()).isEqualTo("카페라테");
        assertThat(ticket.at("/items/0/quantity").asInt()).isEqualTo(2);
        assertThat(ticket.at("/items/0/optionSummary").asString()).contains("차갑게", "귀리 우유", "샷 추가");
        var receipt = receipt(guest, id);
        assertThat(receipt.path("order")).isEqualTo(created);
        var guestUpdates = subscribe(kioskRead(guest, id, "/stream"));
        int version = 1;
        for (String next : List.of("PREPARING", "READY", "COMPLETED")) {
            advance(staff, id, next, version++);
            assertEvent(kitchenUpdates, created, next, version);
            assertEvent(guestUpdates, created, next, version);
            cancel(guest, id, version).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
            var state = data(mvc.perform(kioskRead(guest, id, "/status")).andExpect(status().isOk()));
            var current = receipt(guest, id);
            assertThat(state.path("status").asString()).isEqualTo(next);
            assertThat(state.path("version").asInt()).isEqualTo(version);
            assertThat(current.at("/order/status")).isEqualTo(state.path("status"));
            assertThat(current.at("/order/version")).isEqualTo(state.path("version"));
            assertThat(current.path("receiptId")).isEqualTo(receipt.path("receiptId"));
            assertThat(current.path("issuedAt")).isEqualTo(receipt.path("issuedAt"));
            assertThat(current.at("/order/items")).isEqualTo(quoted.path("items"));
            assertThat(current.at("/order/payment")).isEqualTo(created.path("payment"));
        }
        var completedBoard = data(mvc.perform(get(KITCHEN).session(staff)).andExpect(status().isOk()));
        assertThat(completedBoard.path("items").valueStream()).noneMatch(t -> id.equals(t.path("id").asString()));
        guest.invalidate();
        staff.invalidate();
    }

    @ParameterizedTest
    @CsvSource({"ORDER_NUMBER,", "SMS,+12025550123", "KAKAO_ALIMTALK,+12025550124"})
    void chosenPickupChannelIsProcessedOnceAcrossRacingReadyRequestsAndHandoff(String channel, String phone) throws Exception {
        var created = orderWithNotification(channel, phone);
        String id = created.path("id").asString();
        var stream = subscribe(kioskRead(guest, id, "/stream"));
        var employee = signIn(Role.EMPLOYEE);
        var manager = signIn(Role.ADMIN);
        assertThat(pickupMessages(id)).isEmpty();
        advance(employee, id, "PREPARING", 1);
        assertThat(pickupMessages(id)).isEmpty();

        var gate = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var replies = List.of(employee, manager).stream().map(staff -> pool.submit(() -> {
                gate.await(10, TimeUnit.SECONDS);
                return changeStatus(staff, id, "READY", 2).andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(replies.get(0).get(10, TimeUnit.SECONDS), replies.get(1).get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertEvent(stream, created, "READY", 3);
        var received = pickupMessages(id);
        if (phone == null) {
            assertThat(received).isEmpty();
        } else {
            assertThat(received).singleElement().satisfies(message -> {
                assertThat(message.get("channel")).isEqualTo(channel);
                assertThat(message.get("phone_number")).isEqualTo(phone);
                assertThat((String) message.get("message")).contains(created.path("orderNo").asString());
                assertThat(message.get("accepted_at")).isNotNull();
            });
        }
        changeStatus(employee, id, "READY", 2).andExpect(status().isConflict());
        changeStatus(employee, id, "READY", 3).andExpect(status().isConflict());
        advance(employee, id, "COMPLETED", 3);
        assertEvent(stream, created, "COMPLETED", 4);
        assertThat(stream.getResponse().getContentAsString(StandardCharsets.UTF_8)).containsOnlyOnce("\"status\":\"READY\"");
        assertThat(receipt(guest, id).at("/order/notificationChannel").asString()).isEqualTo(channel);
        assertThat(pickupMessages(id)).isEqualTo(received);
        guest.invalidate();
    }

    @Test
    void rolledBackReadyAndCancelledOrdersDoNotReachTheSimulatedProvider() throws Exception {
        String id = orderWithNotification("SMS", "+12025550126").path("id").asString();
        var employee = signIn(Role.EMPLOYEE);
        advance(employee, id, "PREPARING", 1);
        transactions.executeWithoutResult(tx -> {
            kitchen.advance(UUID.fromString(id), new KitchenOrderState.Advance(2L, KitchenStatus.READY));
            tx.setRollbackOnly();
        });
        assertThat(receipt(guest, id).at("/order/status").asString()).isEqualTo("PREPARING");
        assertThat(pickupMessages(id)).isEmpty();
        advance(employee, id, "READY", 2);
        assertThat(pickupMessages(id)).hasSize(1);

        String cancelled = orderWithNotification("KAKAO_ALIMTALK", "+12025550127").path("id").asString();
        cancel(guest, cancelled, 1).andExpect(status().isOk());
        changeStatus(employee, cancelled, "READY", 2).andExpect(status().isConflict());
        assertThat(pickupMessages(cancelled)).isEmpty();
    }

    private JsonNode orderWithNotification(String channel, String phone) throws Exception {
        var body = new HashMap<String, Object>(payment(quote(guest), "APPROVED"));
        body.put("notification", phone == null ? Map.of("channel", channel) : Map.of("channel", channel, "phoneNumber", phone));
        return data(pay(guest, UUID.randomUUID(), body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.notificationChannel").value(channel))
                .andExpect(jsonPath("$.data.phoneNumber").doesNotExist()));
    }

    private List<Map<String, Object>> pickupMessages(String orderId) {
        return db.queryForList("select channel, phone_number, message, accepted_at from simulated_pickup_message where order_id = ?",
                UUID.fromString(orderId));
    }

    @Test
    void checkoutAndOrderReadsRequireTheDeviceKeySessionOwnershipAndCsrfForWrites() throws Exception {
        var body = payment(quote(guest), "APPROVED");
        var key = UUID.randomUUID();
        mvc.perform(orderRequest(guest, key, body).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(orderRequest(guest, key, body).header(KEY_HEADER, DEVICE)).andExpect(status().isForbidden());
        var other = new MockHttpSession();
        pay(other, key, body).andExpect(status().isConflict());
        var created = data(pay(guest, key, body).andExpect(status().isCreated()));
        String id = created.path("id").asString();
        var outsider = signIn(Role.USER);
        for (String path : List.of("", "/receipt", "/status", "/stream")) {
            mvc.perform(kioskRead(other, id, path)).andExpect(status().isNotFound());
            mvc.perform(get(KIOSK + "/" + id + path).session(guest).header(KEY_HEADER, "other-device-key"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get("/app/users/orders/" + id + path).session(outsider)).andExpect(status().isNotFound());
        }
        cancel(other, id, 1).andExpect(status().isNotFound());
        mvc.perform(post(KIOSK + "/" + id + "/cancel").session(guest).header(KEY_HEADER, DEVICE)
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":1}"))
                .andExpect(status().isForbidden());
        var oldUpdates = subscribe(kioskRead(guest, id, "/stream"));
        mvc.perform(post("/app/logout").session(guest).with(csrf())).andExpect(status().isOk());
        assertThat(guest.isInvalid()).isTrue();
        var nextGuest = new MockHttpSession();
        mvc.perform(kioskRead(nextGuest, id, "/receipt")).andExpect(status().isNotFound());
        var staff = signIn(Role.EMPLOYEE);
        advance(staff, id, "PREPARING", 1);
        assertThat(oldUpdates.getAsyncResult(15000)).isNull();
        assertThat(oldUpdates.getResponse().getContentAsString()).doesNotContain("event:order-changed");
    }

    @Test
    void handoffWaitsForTheActiveCheckoutSessionMutexBeforeInvalidatingTheGuest() throws Exception {
        var acquiring = new CountDownLatch(1);
        var visit = new MockHttpSession() {
            @Override
            public Object getAttribute(String name) {
                Object value = super.getAttribute(name);
                if (WebUtils.SESSION_MUTEX_ATTRIBUTE.equals(name)) acquiring.countDown();
                return value;
            }
        };
        Object checkoutMutex = new Object();
        visit.setAttribute(WebUtils.SESSION_MUTEX_ATTRIBUTE, checkoutMutex);
        var pool = Executors.newSingleThreadExecutor();
        try {
            Future<MvcResult> logout;
            synchronized (checkoutMutex) {
                logout = pool.submit(() -> mvc.perform(post("/app/logout").session(visit).with(csrf())).andReturn());
                assertThat(acquiring.await(5, TimeUnit.SECONDS)).isTrue();
                assertThat(visit.isInvalid()).isFalse();
                assertThat(logout.isDone()).isFalse();
            }
            assertThat(logout.get(5, TimeUnit.SECONDS).getResponse().getStatus()).isEqualTo(200);
            assertThat(visit.isInvalid()).isTrue();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void memberKioskCheckoutReachesStaffAndTheSameMembersIndependentWebLogin() throws Exception {
        String username = "returning-kiosk-member";
        String memberId = registerMember(username);
        var kiosk = loginMember(username);
        var quoted = data(mvc.perform(quoteRequest(kiosk).header(EXPECTED_MEMBER, memberId)).andExpect(status().isOk()));
        var key = UUID.randomUUID();
        var approved = payment(quoted, "APPROVED");
        var order = data(payAs(kiosk, key, approved, memberId).andExpect(status().isCreated()));
        assertThat(data(payAs(kiosk, key, approved, memberId).andExpect(status().isCreated()))).isEqualTo(order);
        String id = order.path("id").asString();
        assertThat(order.path("items")).isEqualTo(quoted.path("items"));
        assertThat(order.at("/payment/amount")).isEqualTo(quoted.path("totalSellAmount"));
        var kioskReceipt = receipt(kiosk, id);
        var staff = signIn(Role.EMPLOYEE);
        var board = data(mvc.perform(get(KITCHEN).session(staff)).andExpect(status().isOk()));
        assertThat(board.path("items").valueStream()).anyMatch(ticket -> order.path("id").equals(ticket.path("id"))
                && quoted.path("totalSellAmount").equals(ticket.path("totalSellAmount"))
                && "RECEIVED".equals(ticket.path("status").asString()));
        assertThat(data(mvc.perform(get(KITCHEN + "/" + id).session(staff)).andExpect(status().isOk()))).isEqualTo(order);

        mvc.perform(post("/app/logout").session(kiosk).with(csrf())).andExpect(status().isOk());
        assertThat(kiosk.isInvalid()).isTrue();
        var web = loginMember(username);
        mvc.perform(get("/app/users/orders").session(web)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(id))
                .andExpect(jsonPath("$.data.items[0].orderNo").value(order.path("orderNo").asString()));
        assertThat(data(mvc.perform(get("/app/users/orders/" + id + "/receipt").session(web))
                .andExpect(status().isOk()))).isEqualTo(kioskReceipt);
        assertThat(kioskReceipt.path("order")).isEqualTo(order);
        var other = signIn(Role.USER);
        mvc.perform(get("/app/users/orders").session(other)).andExpect(jsonPath("$.data.items.length()").value(0));
        for (String path : List.of("", "/receipt")) {
            mvc.perform(get("/app/users/orders/" + id + path).session(other)).andExpect(status().isNotFound());
            mvc.perform(kioskRead(guest, id, path)).andExpect(status().isNotFound());
        }
    }

    @Test
    void staleMemberCheckoutCannotIssueOrPayForAReplacementGuestOrAccount() throws Exception {
        String username = "expired-kiosk-member";
        String expectedId = registerMember(username);
        var member = loginMember(username);
        var body = payment(quote(member), "APPROVED");
        mvc.perform(post("/app/logout").session(member).with(csrf())).andExpect(status().isOk());
        long before = orders.count();
        for (var replacement : List.of(guest, signIn(Role.USER))) {
            mvc.perform(quoteRequest(replacement).header(EXPECTED_MEMBER, expectedId)).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("SESSION_ENDED"));
            payAs(replacement, UUID.randomUUID(), body, expectedId).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("SESSION_ENDED"));
            var replacementQuote = payment(quote(replacement), "APPROVED");
            payAs(replacement, UUID.randomUUID(), replacementQuote, expectedId).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("SESSION_ENDED"));
        }
        assertThat(orders.count()).isEqualTo(before);
    }

    @Test
    void aDeclineCanBeRetriedWithANewKeyAndCancellationRefundsOnlyOnce() throws Exception {
        var quoted = quote(guest);
        var declined = payment(quoted, "DECLINED");
        var declineKey = UUID.randomUUID();
        long initialOrders = orders.count();
        for (int i = 0; i < 2; i++) {
            pay(guest, declineKey, declined).andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("PAYMENT_DECLINED"));
        }
        assertThat(orders.count()).isEqualTo(initialOrders);
        var approved = payment(quoted, "APPROVED");
        pay(guest, declineKey, approved).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_CONFLICT"));
        var key = UUID.randomUUID();
        var order = data(pay(guest, key, approved).andExpect(status().isCreated()));
        String id = order.path("id").asString();
        var before = receipt(guest, id);
        cancel(guest, id, 1).andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        var refunded = receipt(guest, id);
        assertThat(refunded.at("/order/payment/status").asString()).isEqualTo("REFUNDED");
        assertThat(refunded.at("/order/payment/amount")).isEqualTo(quoted.path("totalSellAmount"));
        assertThat(refunded.at("/order/payment/refundedAt").isString()).isTrue();
        assertThat(refunded.path("receiptId")).isEqualTo(before.path("receiptId"));
        cancel(guest, id, 2).andExpect(status().isConflict());
        assertThat(data(pay(guest, key, approved).andExpect(status().isCreated()))).isEqualTo(order);
        assertThat(receipt(guest, id)).isEqualTo(refunded);
        assertThat(orders.count()).isEqualTo(initialOrders + 1);
    }

    @Test
    void concurrentPaymentRetriesCommitOneGuestOrderAndConsumeTheQuote() throws Exception {
        var body = payment(quote(guest), "APPROVED");
        var key = UUID.randomUUID();
        long initialOrders = orders.count();
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<JsonNode> confirm = () -> {
            ready.countDown();
            assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
            return data(pay(guest, key, body).andExpect(status().isCreated()));
        };
        try {
            var first = pool.submit(confirm);
            var second = pool.submit(confirm);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS)).isEqualTo(second.get(15, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
        pay(guest, UUID.randomUUID(), body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("QUOTE_CONSUMED"));
        assertThat(orders.count()).isEqualTo(initialOrders + 1);
    }

    @Test
    void theServerRechecksCatalogPricesBeforeChargingTheKioskQuote() throws Exception {
        var body = payment(quote(guest), "APPROVED");
        long initialOrders = orders.count();
        db.update("update menu_item set sell_price = 4600 where id = ?", UUID.fromString(LATTE));
        try {
            pay(guest, UUID.randomUUID(), body).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("PRICE_CHANGED"));
            assertThat(orders.count()).isEqualTo(initialOrders);
        } finally {
            db.update("update menu_item set sell_price = 4500 where id = ?", UUID.fromString(LATTE));
        }
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }

    private MockHttpSession signIn(Role role) {
        var user = users.save(new User(UUID.randomUUID().toString(), "unused", "테스트", role));
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return session;
    }

    private JsonNode quote(MockHttpSession session) throws Exception {
        return data(mvc.perform(quoteRequest(session)).andExpect(status().isOk()));
    }

    private String registerMember(String username) throws Exception {
        var account = Map.of("id", username, "name", "단골", "password", "test-password");
        var registered = data(mvc.perform(post("/app/users/register").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(account))).andExpect(status().isCreated()));
        return registered.path("id").asString();
    }

    private MockHttpSession loginMember(String username) throws Exception {
        return (MockHttpSession) mvc.perform(post("/app/users/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("id", username, "password", "test-password")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("USER")).andReturn().getRequest().getSession(false);
    }

    private MockHttpServletRequestBuilder quoteRequest(MockHttpSession session) {
        var items = List.of(Map.of("menuId", LATTE, "quantity", 2, "optionItemIds", List.of(COLD, OAT, SHOT)),
                Map.of("menuId", COOKIE, "quantity", 1, "optionItemIds", List.of()));
        return post("/app/orders/quote").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("items", items)));
    }

    private Map<String, ?> payment(JsonNode quote, String result) {
        return Map.of("quoteId", quote.path("quoteId").asString(), "orderType", "TAKE_OUT",
                "payment", Map.of("method", "DEBIT_CARD"), "notification", Map.of("channel", "ORDER_NUMBER"), "mockResult", result);
    }

    private MockHttpServletRequestBuilder orderRequest(MockHttpSession session, UUID key, Map<String, ?> body) {
        return post(KIOSK).session(session).header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private ResultActions pay(MockHttpSession session, UUID key, Map<String, ?> body) throws Exception {
        return mvc.perform(orderRequest(session, key, body).header(KEY_HEADER, DEVICE).with(csrf()));
    }

    private ResultActions payAs(MockHttpSession session, UUID key, Map<String, ?> body, String expectedMember) throws Exception {
        return mvc.perform(orderRequest(session, key, body).header(KEY_HEADER, DEVICE)
                .header(EXPECTED_MEMBER, expectedMember).with(csrf()));
    }

    private MockHttpServletRequestBuilder kioskRead(MockHttpSession session, String id, String suffix) {
        return get(KIOSK + "/" + id + suffix).session(session).header(KEY_HEADER, DEVICE);
    }

    private JsonNode receipt(MockHttpSession session, String id) throws Exception {
        return data(mvc.perform(kioskRead(session, id, "/receipt")).andExpect(status().isOk()));
    }

    private ResultActions cancel(MockHttpSession session, String id, int version) throws Exception {
        return mvc.perform(post(KIOSK + "/" + id + "/cancel").session(session).header(KEY_HEADER, DEVICE).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("expectedVersion", version))));
    }

    private void advance(MockHttpSession staff, String id, String next, int version) throws Exception {
        changeStatus(staff, id, next, version).andExpect(status().isOk());
    }

    private ResultActions changeStatus(MockHttpSession staff, String id, String next, int version) throws Exception {
        return mvc.perform(patch(KITCHEN + "/" + id + "/status").session(staff).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("status", next, "expectedVersion", version))));
    }

    private MvcResult subscribe(MockHttpServletRequestBuilder requestBuilder) throws Exception {
        return mvc.perform(requestBuilder.accept(MediaType.TEXT_EVENT_STREAM)).andExpect(status().isOk())
                .andExpect(request().asyncStarted()).andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andReturn();
    }

    private void assertEvent(MvcResult subscription, JsonNode order, String status, int version) {
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            var text = subscription.getResponse().getContentAsString(StandardCharsets.UTF_8);
            var frames = text.substring(0, Math.max(0, text.lastIndexOf("\n\n"))).split("\n\n");
            assertThat(frames).anyMatch(frame -> {
                if (!frame.startsWith("event:order-changed\ndata:")) return false;
                var event = json.readTree(frame.substring(frame.indexOf("data:") + 5));
                return order.path("id").equals(event.path("orderId")) && order.path("orderNo").equals(event.path("orderNo"))
                        && status.equals(event.path("status").asString()) && version == event.path("version").asInt();
            });
        });
    }
}
