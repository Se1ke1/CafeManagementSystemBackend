package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.service.AccountService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:member-cart-tests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER")
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Sql(statements = {"delete from member_cart_option", "delete from member_cart_line", "delete from member_cart",
        "delete from menu_option_item", "delete from menu_option", "delete from menu_item", "delete from category",
        "delete from `user`"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemberCartHttpTests {
    private static final String CART = "/app/users/cart";
    private final UUID cookie = UUID.randomUUID();
    private final UUID latte = UUID.randomUUID();
    private final UUID oat = UUID.randomUUID();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountService accounts;
    private User owner;

    @BeforeEach
    void seed() {
        owner = accounts.create("owner", "password", "회원", Role.USER);
        UUID category = UUID.randomUUID();
        UUID milk = UUID.randomUUID();
        jdbc.update("""
                insert into category (id, category_name, state, created_at, updated_at)
                values (?, 'Cafe', true, current_timestamp, current_timestamp)
                """, category);
        for (var menu : List.of(cookie, latte)) {
            jdbc.update("""
                    insert into menu_item (id, category_id, name, base_price, sell_price, state, created_at, updated_at)
                    values (?, ?, ?, 5000, 4200, true, current_timestamp, current_timestamp)
                    """, menu, category, menu.equals(cookie) ? "Cookie" : "Latte");
        }
        jdbc.update("""
                insert into menu_option (id, menu_item_id, option_name, is_required, is_multiple, state, created_at, updated_at)
                values (?, ?, 'Milk', true, false, true, current_timestamp, current_timestamp)
                """, milk, latte);
        jdbc.update("""
                insert into menu_option_item (id, menu_option_id, item_name, base_price, sell_price, state, created_at, updated_at)
                values (?, ?, 'Oat', 500, 100, true, current_timestamp, current_timestamp)
                """, oat, milk);
    }

    @Test
    void onlyTheOwnerRestoresTheSelectionAcrossSessionsAndPricesFollowTheCatalog() throws Exception {
        MockHttpSession first = session(owner);
        read(first).andExpect(content().json("""
                {"success":true,"data":{"version":0,"items":[],"totalBaseAmount":0,"totalSellAmount":0},"error":null}
                """));
        replace(first, 0, item(latte, 2, oat), item(cookie, 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.totalBaseAmount").value(16000))
                .andExpect(jsonPath("$.data.totalSellAmount").value(12800));

        jdbc.update("update menu_item set sell_price = 3900 where id = ?", latte);
        MockHttpSession second = session(owner);
        read(second).andExpect(jsonPath("$.data.items[0].selection.optionItemIds[0]").value(oat.toString()))
                .andExpect(jsonPath("$.data.items[0].pricing.unitSellAmount").value(4000))
                .andExpect(jsonPath("$.data.totalSellAmount").value(12200));
        var other = session(accounts.create("other", "password", "다른 회원", Role.USER));
        read(other).andExpect(jsonPath("$.data.items").isEmpty()).andExpect(jsonPath("$.data.version").value(0));
        replace(other, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        replace(second, 1, item(cookie, 3)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].selection.quantity").value(3));
        replace(first, 1).andExpect(status().isConflict());
        replace(first, 2).andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(3));
        read(second).andExpect(jsonPath("$.data.items").isEmpty()).andExpect(jsonPath("$.data.totalSellAmount").value(0));
    }

    @Test
    void deletedOptionsRetainTheirLastSavedLabelUntilThatSelectionIsRemoved() throws Exception {
        var member = session(owner);
        String withOat = item(latte, 1, oat);
        replace(member, 0, withOat, item(cookie, 1)).andExpect(status().isOk());
        jdbc.update("delete from menu_option_item where id = ?", oat);
        jdbc.update("update menu_item set name = 'Renamed' where id = ?", latte);

        read(member).andExpect(jsonPath("$.data.items[0].availability").value("OPTIONS_CHANGED"))
                .andExpect(jsonPath("$.data.items[0].pricing").value(nullValue()))
                .andExpect(jsonPath("$.data.items[0].lastSelectionLabel").value(containsString("Latte")))
                .andExpect(jsonPath("$.data.items[0].lastSelectionLabel").value(containsString("Oat")))
                .andExpect(jsonPath("$.data.totalBaseAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.totalSellAmount").value(nullValue()));
        replace(member, 1, withOat, item(cookie, 2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].lastSelectionLabel").value(containsString("Oat")));
        replace(member, 2, item(latte, 2, oat)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("INVALID_OPTIONS"));
        read(member).andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.items[1].selection.quantity").value(2));
        replace(member, 2, item(cookie, 2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalSellAmount").value(8400));
        assertThat(jdbc.queryForObject("select count(*) from member_cart_option", Long.class)).isZero();
    }

    @Test
    void quotingASavedCartRequiresTheMembersOwnVersionAndEverySelection() throws Exception {
        var member = session(owner);
        var other = session(accounts.create("other", "password", "다른 회원", Role.USER));
        var withOat = item(latte, 2, oat);
        var withCookie = item(cookie, 1);
        replace(member, 0, withOat, withCookie).andExpect(status().isOk());
        replace(other, 0, item(cookie, 4)).andExpect(status().isOk());
        quote(member, 0, withOat, withCookie).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        quote(member, 1, withOat).andExpect(status().isConflict());
        quote(other, 1, withOat, withCookie).andExpect(status().isConflict());
        quote(member, 1, withCookie, withOat).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quoteId").isString())
                .andExpect(jsonPath("$.data.totalSellAmount").value(12800));
        read(member).andExpect(jsonPath("$.data.version").value(1)).andExpect(jsonPath("$.data.items.length()").value(2));
        read(other).andExpect(jsonPath("$.data.items[0].selection.quantity").value(4));
    }

    @Test
    void soldOutAndDeletedMenusCanBeIdentifiedAndRemoved() throws Exception {
        var member = session(owner);
        replace(member, 0, item(cookie, 1), item(latte, 1, oat)).andExpect(status().isOk());
        jdbc.update("delete from menu_item where id = ?", cookie);
        jdbc.update("update menu_item set status = 'SOLD_OUT' where id = ?", latte);
        read(member).andExpect(jsonPath("$.data.items[0].availability").value("UNAVAILABLE"))
                .andExpect(jsonPath("$.data.items[0].lastSelectionLabel").value(containsString("Cookie")))
                .andExpect(jsonPath("$.data.items[1].availability").value("SOLD_OUT"))
                .andExpect(jsonPath("$.data.items[1].lastSelectionLabel").value(containsString("Oat")));
        replace(member, 1).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalBaseAmount").value(0));
        replace(member, 2, item(latte, 1, oat)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("SOLD_OUT"));
        read(member).andExpect(jsonPath("$.data.version").value(2)).andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void versionLimitLeavesTheStoredCartIntact() throws Exception {
        long maxVersion = 9_007_199_254_740_991L;
        var member = session(owner);
        replace(member, 0, item(cookie, 1)).andExpect(status().isOk());
        jdbc.update("update member_cart set cart_version = ? where user_id = ?", maxVersion, owner.getId());
        replace(member, maxVersion).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
        read(member).andExpect(jsonPath("$.data.version").value(maxVersion))
                .andExpect(jsonPath("$.data.items[0].selection.menuId").value(cookie.toString()));
    }

    @Test
    void twoSimultaneousFirstSavesProduceOneWinner() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var writes = List.of(item(cookie, 1), item(latte, 1, oat)).stream().map(line -> pool.submit(() -> {
                var member = session(owner);
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("Concurrent writes did not start");
                }
                return replace(member, 0, line).andReturn().getResponse().getStatus();
            })).toList();
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(writes.get(0).get(15, TimeUnit.SECONDS), writes.get(1).get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
            read(session(owner)).andExpect(jsonPath("$.data.version").value(1))
                    .andExpect(jsonPath("$.data.items.length()").value(1));
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void cartReadsAndWritesRequireMemberRoleAndWritesRequireCsrf() throws Exception {
        mvc.perform(get(CART)).andExpect(status().isUnauthorized());
        replace(new MockHttpSession(), 0).andExpect(status().isUnauthorized());
        for (Role role : List.of(Role.EMPLOYEE, Role.ADMIN)) {
            var staff = session(accounts.create(role.name(), "password", "직원", role));
            mvc.perform(get(CART).session(staff)).andExpect(status().isForbidden());
            replace(staff, 0).andExpect(status().isForbidden());
        }
        mvc.perform(put(CART).session(session(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedVersion\":0,\"items\":[]}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("CSRF_INVALID"));
    }

    private ResultActions read(MockHttpSession member) throws Exception {
        return mvc.perform(get(CART).session(member)).andExpect(status().isOk());
    }

    private ResultActions replace(MockHttpSession member, long version, String... items) throws Exception {
        return mvc.perform(put(CART).session(member).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":%d,\"items\":[%s]}".formatted(version, String.join(",", items))));
    }

    private ResultActions quote(MockHttpSession member, long version, String... items) throws Exception {
        return mvc.perform(post("/app/orders/quote").session(member).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartVersion\":%d,\"items\":[%s]}".formatted(version, String.join(",", items))));
    }

    private String item(UUID menu, int quantity, UUID... options) {
        String ids = String.join(",", List.of(options).stream().map(id -> "\"" + id + "\"").toList());
        return "{\"menuId\":\"%s\",\"quantity\":%d,\"optionItemIds\":[%s]}".formatted(menu, quantity, ids);
    }

    private MockHttpSession session(User user) {
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return session;
    }
}
