package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:customer-checkout;MODE=MySQL;NON_KEYWORDS=USER",
        "spring.jpa.defer-datasource-initialization=true", "spring.sql.init.mode=always",
        "spring.sql.init.data-locations=file:./db/samples/catalog-local.sql"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class CustomerCheckoutHttpTests {
    private static final String ORDERS = "/app/users/orders";
    private static final String CART = "/app/users/cart";
    private static final String LATTE = "00000000-0000-4000-8000-000000000010";
    private static final String COOKIE = "00000000-0000-4000-8000-000000000012";
    private static final List<Map<String, Object>> ITEMS = List.of(
            Map.of("menuId", LATTE, "quantity", 2, "optionItemIds", List.of(
                    "00000000-0000-4000-8000-000000000031", "00000000-0000-4000-8000-000000000032",
                    "00000000-0000-4000-8000-000000000033")),
            Map.of("menuId", COOKIE, "quantity", 1, "optionItemIds", List.of()));
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    private User member;
    private MockHttpSession session;

    @BeforeEach
    void setup() {
        member = users.save(new User(UUID.randomUUID().toString(), "unused", "회원", Role.USER));
        session = sessionFor(member);
    }

    @Test
    void approvalPersistsTheQuoteAndClearsOnlyThePaidCartVersion() throws Exception {
        var quote = savedQuote();
        var key = UUID.randomUUID();
        var request = payment(quote, "APPROVED");
        var order = data(submit(session, key, request).andExpect(status().isCreated()));
        assertThat(order.path("items")).isEqualTo(quote.path("items"));
        assertThat(order.path("totalBaseAmount").asLong()).isEqualTo(15000);
        assertThat(order.path("totalSellAmount").asLong()).isEqualTo(13400);
        assertThat(order.at("/payment/amount").asLong()).isEqualTo(13400);
        assertThat(order.at("/payment/status").asString()).isEqualTo("PAID");
        assertThat(order.at("/payment/selection/provider").asString()).isEqualTo("KAKAO_PAY");
        assertThat(order.path("status").asString()).isEqualTo("RECEIVED");
        assertThat(order.path("orderNo").asString()).isNotBlank();
        String url = ORDERS + "/" + order.path("id").asString();
        var nextSession = sessionFor(member);
        mvc.perform(get(CART).session(nextSession)).andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.version").value(2)).andExpect(jsonPath("$.data.totalSellAmount").value(0));
        var receipt = data(mvc.perform(get(url + "/receipt").session(nextSession)).andExpect(status().isOk()));
        assertThat(receipt.path("order")).isEqualTo(order);
        assertThat(receipt.path("receiptId").asString()).matches("[0-9a-f-]{36}");
        replace(2);
        // A retried payment must not clear a newer cart, even after the original session ends.
        assertThat(data(submit(nextSession, key, request).andExpect(status().isCreated()))).isEqualTo(order);
        mvc.perform(get(CART).session(nextSession)).andExpect(jsonPath("$.data.items.length()").value(2));
        submit(session, UUID.randomUUID(), request).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("QUOTE_CONSUMED"));
        var other = sessionFor(users.save(new User(UUID.randomUUID().toString(), "unused", "다른 회원", Role.USER)));
        mvc.perform(get(url + "/receipt").session(other)).andExpect(status().isNotFound());
        mvc.perform(get(url).session(other)).andExpect(status().isNotFound());
        db.update("update menu_item set name = 'Changed', sell_price = 100 where id = ?", UUID.fromString(LATTE));
        try {
            assertThat(data(mvc.perform(get(url + "/receipt").session(nextSession)).andExpect(status().isOk())))
                    .isEqualTo(receipt);
            assertThat(data(mvc.perform(get(url).session(nextSession)).andExpect(status().isOk()))).isEqualTo(order);
        } finally {
            db.update("update menu_item set name = '카페라테', sell_price = 4500 where id = ?", UUID.fromString(LATTE));
        }
        var staff = sessionFor(users.save(new User(UUID.randomUUID().toString(), "unused", "직원", Role.EMPLOYEE)));
        mvc.perform(post("/app/manager/orders/" + order.path("id").asString() + "/cancel")
                .session(staff).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":1}")).andExpect(status().isOk());
        var refunded = data(mvc.perform(get(url + "/receipt").session(nextSession)).andExpect(status().isOk()));
        assertThat(refunded.path("receiptId")).isEqualTo(receipt.path("receiptId"));
        assertThat(refunded.path("issuedAt")).isEqualTo(receipt.path("issuedAt"));
        assertThat(refunded.at("/order/items")).isEqualTo(quote.path("items"));
        assertThat(refunded.at("/order/status").asString()).isEqualTo("CANCELLED");
        assertThat(refunded.at("/order/payment/status").asString()).isEqualTo("REFUNDED");
        assertThat(refunded.at("/order/payment/refundedAt").isString()).isTrue();
        assertThat(data(submit(nextSession, key, request).andExpect(status().isCreated()))).isEqualTo(order);
    }

    @Test
    void declinedPaymentIsReplayableAndLeavesTheSameCartForANewAttempt() throws Exception {
        var quote = savedQuote();
        long before = orders.count();
        var key = UUID.randomUUID();
        var declined = payment(quote, "DECLINED");
        for (int attempt = 0; attempt < 2; attempt++) {
            submit(session, key, declined).andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("PAYMENT_DECLINED"));
        }
        var approved = payment(quote, "APPROVED");
        submit(session, key, approved).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("IDEMPOTENCY_CONFLICT"));
        assertThat(orders.count()).isEqualTo(before);
        mvc.perform(get(CART).session(session)).andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.totalSellAmount").value(13400));
        submit(session, UUID.randomUUID(), approved).andExpect(status().isCreated());
        assertThat(orders.count()).isEqualTo(before + 1);
    }

    @Test
    void staleCartAndChangedCatalogRequireANewQuoteBeforePayment() throws Exception {
        var quote = savedQuote();
        long before = orders.count();
        replace(1);
        submit(session, UUID.randomUUID(), payment(quote, "APPROVED")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        var current = quote(Map.of("cartVersion", 2, "items", ITEMS));
        db.update("update menu_item set sell_price = 4600 where id = ?", UUID.fromString(LATTE));
        try {
            submit(session, UUID.randomUUID(), payment(current, "APPROVED")).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("PRICE_CHANGED"));
        } finally {
            db.update("update menu_item set sell_price = 4500 where id = ?", UUID.fromString(LATTE));
        }
        assertThat(orders.count()).isEqualTo(before);
        mvc.perform(get(CART).session(session)).andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2));
    }

    @Test
    void directQuoteIsBoundToItsSessionAndNeverClearsTheSavedCart() throws Exception {
        replace(0);
        var request = payment(quote(Map.of("items", ITEMS)), "APPROVED");
        submit(sessionFor(member), UUID.randomUUID(), request).andExpect(status().isConflict());
        mvc.perform(post(ORDERS).session(session).contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", UUID.randomUUID()).content(json.writeValueAsString(request)))
                .andExpect(status().isForbidden());
        submit(new MockHttpSession(), UUID.randomUUID(), request).andExpect(status().isUnauthorized());
        submit(session, UUID.randomUUID(), request).andExpect(status().isCreated());
        mvc.perform(get(CART).session(session)).andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.totalSellAmount").value(13400));
    }

    @Test
    void invalidPaymentAndMissingIdempotencyKeyLeaveTheQuoteAvailable() throws Exception {
        var request = payment(savedQuote(), "APPROVED");
        var key = UUID.randomUUID();
        for (Map<String, ?> change : List.of(
                Map.of("payment", Map.of("method", "CREDIT_CARD", "provider", "KAKAO_PAY")),
                Map.of("payment", Map.of("method", "MOBILE_PAY")),
                Map.of("notification", Map.of("channel", "SMS", "phoneNumber", "invalid")),
                Map.of("totalSellAmount", 1))) {
            Map<String, Object> invalid = new HashMap<>(request);
            invalid.putAll(change);
            submit(session, key, invalid).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ORDERS).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request))).andExpect(status().isBadRequest());
        submit(session, key, request).andExpect(status().isCreated());
    }

    @Test
    void failureWhileClearingTheCartRollsBackPaymentAndItsIdempotencyKey() throws Exception {
        replace(0);
        long max = 9_007_199_254_740_991L;
        db.update("update member_cart set cart_version = ? where user_id = ?", max, member.getId());
        var request = payment(quote(Map.of("cartVersion", max, "items", ITEMS)), "APPROVED");
        long before = orders.count();
        var key = UUID.randomUUID();
        submit(session, key, request).andExpect(status().isBadRequest());
        assertThat(orders.count()).isEqualTo(before);
        mvc.perform(get(CART).session(session)).andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.version").value(max));
        // A direct quote uses the same payment key only if the previous transaction really rolled back.
        submit(session, key, payment(quote(Map.of("items", ITEMS)), "APPROVED")).andExpect(status().isCreated());
    }

    @Test
    void concurrentRetriesCommitOneOrderAndReturnTheSameId() throws Exception {
        var request = payment(savedQuote(), "APPROVED");
        long before = orders.count();
        var key = UUID.randomUUID();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        Callable<JsonNode> retry = () -> {
            ready.countDown();
            assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
            return data(submit(session, key, request).andExpect(status().isCreated()));
        };
        try {
            var first = pool.submit(retry);
            var second = pool.submit(retry);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(15, TimeUnit.SECONDS)).isEqualTo(second.get(15, TimeUnit.SECONDS));
            assertThat(orders.count()).isEqualTo(before + 1);
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    private MockHttpSession sessionFor(User user) {
        var login = new MockHttpSession();
        login.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return login;
    }

    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }

    private JsonNode savedQuote() throws Exception {
        replace(0);
        return quote(Map.of("cartVersion", 1, "items", ITEMS));
    }

    private void replace(long version) throws Exception {
        mvc.perform(put(CART).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("expectedVersion", version, "items", ITEMS))))
                .andExpect(status().isOk());
    }

    private JsonNode quote(Map<String, ?> body) throws Exception {
        return data(mvc.perform(post("/app/orders/quote").session(session).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk()));
    }

    private Map<String, ?> payment(JsonNode quote, String outcome) {
        return Map.of("quoteId", quote.path("quoteId").asString(), "orderType", "TAKE_OUT",
                "payment", Map.of("method", "MOBILE_PAY", "provider", "KAKAO_PAY"),
                "notification", Map.of("channel", "ORDER_NUMBER"), "mockResult", outcome);
    }

    private ResultActions submit(MockHttpSession login, UUID key, Map<String, ?> body) throws Exception {
        return mvc.perform(post(ORDERS).session(login).with(csrf()).header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }
}
