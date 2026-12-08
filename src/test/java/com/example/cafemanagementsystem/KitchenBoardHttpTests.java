package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.service.AccountService;
import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:kitchen-board-tests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER")
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Sql(statements = {"delete from order_option_item", "delete from order_item", "delete from `order`"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class KitchenBoardHttpTests {
    private static final String BOARD = "/app/manager/orders";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountService accounts;

    @Test
    void employeeCanReadASavedOrder() throws Exception {
        UUID id = saveOrder();
        saveMenuLineWithOption(id);
        MockHttpSession employee = login(Role.EMPLOYEE);

        mvc.perform(get(BOARD).session(employee))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.data.items[0].totalSellAmount").value(4900))
                .andExpect(jsonPath("$.data.items[0].createdAt").isString())
                .andExpect(jsonPath("$.data.items[0].status").value("RECEIVED"))
                .andExpect(jsonPath("$.data.items[0].version").value(1))
                .andExpect(jsonPath("$.data.items[0].items[0].menuName").value("Cold brew"))
                .andExpect(jsonPath("$.data.items[0].items[0].quantity").value(2))
                .andExpect(jsonPath("$.data.items[0].items[0].optionSummary").value(containsString("Oat")))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
        mvc.perform(get(BOARD + "/" + id).session(employee)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].menuName").value("Cold brew"))
                .andExpect(jsonPath("$.data.items[0].quantity").value(2))
                .andExpect(jsonPath("$.data.items[0].optionSummary").value(containsString("Oat")))
                .andExpect(jsonPath("$.data.payment").doesNotExist());
    }

    @Test
    void adminCanOpenAnEmptyBoardAndCustomerAndGuestCannotAccessOrders() throws Exception {
        MockHttpSession admin = login(Role.ADMIN);
        mvc.perform(get(BOARD).session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty())
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));

        UUID id = saveOrder();
        MockHttpSession customer = login(Role.USER);
        mvc.perform(get(BOARD)).andExpect(status().isUnauthorized());
        mvc.perform(get(BOARD).session(customer)).andExpect(status().isForbidden());
        mvc.perform(startPreparing(id).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(cancel(id, 1).with(csrf()).session(customer)).andExpect(status().isForbidden());
        mvc.perform(startPreparing(id).session(admin)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CSRF_INVALID"));
        mvc.perform(cancel(id, 1).session(admin)).andExpect(status().isForbidden());
        assertStoredState(id, "RECEIVED", 1);
    }

    @Test
    void employeesAndAdminsProgressOrdersOneVersionAtATime() throws Exception {
        UUID id = saveOrder();
        MockHttpSession employee = login(Role.EMPLOYEE);
        MockHttpSession admin = login(Role.ADMIN);

        perform(admin, changeStatus(id, "READY", 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATUS_TRANSITION"));
        perform(employee, startPreparing(id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PREPARING"))
                .andExpect(jsonPath("$.data.version").value(2));
        perform(admin, changeStatus(id, "READY", 1)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("VERSION_CONFLICT"));
        perform(admin, cancel(id, 2)).andExpect(status().isConflict());
        assertStoredState(id, "PREPARING", 2);

        perform(admin, changeStatus(id, "READY", 2)).andExpect(status().isOk());
        perform(employee, changeStatus(id, "COMPLETED", 3)).andExpect(status().isOk());
        assertStoredState(id, "COMPLETED", 4);
        mvc.perform(get(BOARD).session(employee)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void cancellingAReceivedOrderRemovesItFromTheBoard() throws Exception {
        UUID id = saveOrder();
        MockHttpSession employee = login(Role.EMPLOYEE);
        perform(employee, cancel(id, 1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.version").value(2));
        assertStoredState(id, "CANCELLED", 2);
        mvc.perform(get(BOARD).session(employee)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isEmpty());
    }

    @Test
    void cursorPaginatesOrdersWithTheSameCreationTimeWithoutLosingOrRepeatingOne() throws Exception {
        UUID a = saveOrder();
        UUID b = saveOrder();
        jdbc.update("update `order` set created_at = timestamp '2026-12-01 09:00:00'");
        MockHttpSession admin = login(Role.ADMIN);

        String first = mvc.perform(get(BOARD).param("limit", "1").session(admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(first, "$.data.nextCursor");
        assertThat(cursor).isNotBlank();
        String last = mvc.perform(get(BOARD).param("limit", "1").param("cursor", cursor).session(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.nextCursor").value(nullValue()))
                .andReturn().getResponse().getContentAsString();
        List<String> firstIds = JsonPath.read(first, "$.data.items[*].id");
        List<String> lastIds = JsonPath.read(last, "$.data.items[*].id");
        assertThat(firstIds).hasSize(1);
        assertThat(lastIds).hasSize(1);
        assertThat(List.of(firstIds.get(0), lastIds.get(0))).containsExactlyInAnyOrder(a.toString(), b.toString());
    }

    @Test
    void simultaneousCancellationAndPreparationHaveExactlyOneWinner() throws Exception {
        UUID id = saveOrder();
        MockHttpSession employee = login(Role.EMPLOYEE);
        MockHttpSession admin = login(Role.ADMIN);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var preparing = pool.submit(concurrentRequest(ready, start, employee, startPreparing(id)));
            var cancellation = pool.submit(concurrentRequest(ready, start, admin, cancel(id, 1)));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            int prepareStatus = preparing.get(10, TimeUnit.SECONDS);
            int cancelStatus = cancellation.get(10, TimeUnit.SECONDS);
            assertThat(List.of(prepareStatus, cancelStatus)).containsExactlyInAnyOrder(200, 409);
            assertStoredState(id, prepareStatus == 200 ? "PREPARING" : "CANCELLED", 2);
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    private Callable<Integer> concurrentRequest(CountDownLatch ready, CountDownLatch start,
                                                MockHttpSession session, MockHttpServletRequestBuilder request) {
        return () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) throw new AssertionError("Concurrent request did not start");
            return perform(session, request).andReturn().getResponse().getStatus();
        };
    }

    private MockHttpServletRequestBuilder startPreparing(UUID id) {
        return changeStatus(id, "PREPARING", 1);
    }

    private MockHttpServletRequestBuilder changeStatus(UUID id, String next, long version) {
        return patch(BOARD + "/{id}/status", id).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status":"%s","expectedVersion":%d}
                        """.formatted(next, version));
    }

    private MockHttpServletRequestBuilder cancel(UUID id, long version) {
        return post(BOARD + "/{id}/cancel", id).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"expectedVersion":%d}
                        """.formatted(version));
    }

    private ResultActions perform(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.session(session).with(csrf()));
    }

    private void assertStoredState(UUID id, String status, int version) {
        var state = jdbc.queryForMap("select kitchen_status, kitchen_version from `order` where id = ?", id);
        assertThat(state.get("kitchen_status")).isEqualTo(status);
        assertThat(state.get("kitchen_version")).isEqualTo((long) version);
    }

    private void saveMenuLineWithOption(UUID orderId) {
        UUID menu = UUID.randomUUID();
        UUID line = UUID.randomUUID();
        UUID option = UUID.randomUUID();
        UUID choice = UUID.randomUUID();
        jdbc.update("""
                insert into menu_item (id, name, base_price, sell_price, state, created_at, updated_at)
                values (?, 'Cold brew', 1500, 2450, true, current_timestamp, current_timestamp)
                """, menu);
        jdbc.update("""
                insert into order_item (id, order_id, menu_item_id, quantity, base_price, sell_price, state, created_at, updated_at)
                values (?, ?, ?, 2, 3000, 4900, true, current_timestamp, current_timestamp)
                """, line, orderId, menu);
        jdbc.update("""
                insert into menu_option (id, menu_item_id, option_name, state, created_at, updated_at)
                values (?, ?, 'Milk', true, current_timestamp, current_timestamp)
                """, option, menu);
        jdbc.update("""
                insert into menu_option_item (id, menu_option_id, item_name, base_price, sell_price, state, created_at, updated_at)
                values (?, ?, 'Oat', 0, 0, true, current_timestamp, current_timestamp)
                """, choice, option);
        jdbc.update("""
                insert into order_option_item (id, order_item_id, menu_option_item_id, base_price, sell_price, state, created_at, updated_at)
                values (random_uuid(), ?, ?, 0, 0, true, current_timestamp, current_timestamp)
                """, line, choice);
    }

    private UUID saveOrder() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into `order` (id, base_price, sell_price, state, created_at, updated_at)
                values (?, 3000, 4900, true, current_timestamp, current_timestamp)
                """, id);
        return id;
    }

    private MockHttpSession login(Role role) throws Exception {
        String endpoint = switch (role) {
            case EMPLOYEE -> "/app/manager/login";
            case ADMIN -> "/app/admin/login";
            case USER -> "/app/users/login";
            default -> throw new IllegalArgumentException("Logins require an account");
        };
        String username = "board-" + UUID.randomUUID();
        accounts.create(username, "test-password", "Tester", role);
        return (MockHttpSession) mvc.perform(post(endpoint).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","password":"test-password"}
                                """.formatted(username)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value(role.name()))
                .andReturn().getRequest().getSession(false);
    }
}
