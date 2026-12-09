package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.menu.entity.*;
import com.example.cafemanagementsystem.domains.menu.repository.*;
import com.example.cafemanagementsystem.domains.menu.service.AdminMenuService;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:admin-menu;MODE=MySQL;NON_KEYWORDS=USER",
        "cafe.kiosk.key=admin-menu-test"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminMenuHttpTests {
    private static final String ADMIN = "/app/admin/menu";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CategoryRepository categories;
    @Autowired MenuItemRepository menus;
    @Autowired MenuOptionRepository groups;
    @Autowired MenuOptionItemRepository choices;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    @Autowired AdminMenuService management;
    @Autowired TransactionTemplate transactions;

    private MockHttpSession admin;
    private UUID menuId;
    private UUID categoryId;
    private UUID groupId;
    private UUID choiceId;

    @BeforeEach
    void seed() {
        admin = session(Role.ADMIN);
        var category = categories.save(Category.builder().categoryName("음료").build());
        categoryId = category.getId();
        var menu = menus.save(MenuItem.builder().name("라테").category(category).basePrice(4500L).sellPrice(4000L).build());
        menuId = menu.getId();
        var group = groups.save(MenuOption.builder().menuItem(menu).optionName("우유").required(true).build());
        groupId = group.getId();
        choiceId = choices.save(MenuOptionItem.builder().option(group).itemName("귀리").basePrice(500L).sellPrice(300L).build()).getId();
    }

    @Test
    void menuManagementRequiresAdminAndCsrfAndCanReadHiddenMenus() throws Exception {
        mvc.perform(get(ADMIN)).andExpect(status().isUnauthorized());
        for (Role role : List.of(Role.USER, Role.EMPLOYEE)) {
            var denied = session(role);
            mvc.perform(get(ADMIN).session(denied)).andExpect(status().isForbidden());
            write(patch(ADMIN + "/" + menuId + "/status"), denied, Map.of("status", "HIDDEN")).andExpect(status().isForbidden());
        }
        mvc.perform(patch(ADMIN + "/" + menuId + "/status").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"HIDDEN\"}")).andExpect(status().isForbidden());
        setStatus("HIDDEN").andExpect(status().isOk());
        mvc.perform(get(ADMIN).session(admin).param("categoryId", categoryId.toString()).param("status", "HIDDEN"))
                .andExpect(jsonPath("$.data.length()").value(1)).andExpect(jsonPath("$.data[0].id").value(menuId.toString()));
        detail().andExpect(jsonPath("$.data.status").value("HIDDEN"));
        mvc.perform(get("/app/menu/" + menuId)).andExpect(status().isNotFound());
        mvc.perform(get(ADMIN).session(admin).param("status", "UNKNOWN")).andExpect(status().isBadRequest());
    }

    @Test
    void fullReplacementPreservesIdsAndSnapshotsAndInvalidatesOldQuotes() throws Exception {
        var web = session(Role.USER);
        var oldQuote = data(quote(web).andExpect(status().isOk()));
        var paid = data(pay(web, false, oldQuote).andExpect(status().isCreated()));
        var oldReceipt = data(mvc.perform(get("/app/users/orders/" + paid.path("id").asString() + "/receipt").session(web)));
        var staleQuote = data(quote(web).andExpect(status().isOk()));
        ObjectNode update = writable();
        update.put("sellPrice", 4900);
        ObjectNode group = (ObjectNode) update.at("/optionGroups/0");
        ObjectNode choice = (ObjectNode) group.at("/items/0");
        choice.put("name", "오트").put("sellPrice", 400);
        ObjectNode first = choice.deepCopy();
        first.remove("id");
        first.put("name", "저지방").put("sellPrice", -200);
        ((ArrayNode) group.path("items")).insert(0, first);
        var changed = data(replace(update).andExpect(status().isOk()));
        assertThat(changed.at("/optionGroups/0/id").asString()).isEqualTo(groupId.toString());
        assertThat(changed.at("/optionGroups/0/items/0/name").asString()).isEqualTo("저지방");
        assertThat(changed.at("/optionGroups/0/items/1/id").asString()).isEqualTo(choiceId.toString());
        assertThat(data(mvc.perform(get("/app/menu/" + menuId)))).isEqualTo(changed);
        pay(web, false, staleQuote).andExpect(status().isConflict()).andExpect(jsonPath("$.error.code").value("PRICE_CHANGED"));
        quote(web).andExpect(jsonPath("$.data.totalSellAmount").value(10600));

        var removal = writable();
        ((ArrayNode) removal.at("/optionGroups/0/items")).remove(1);
        replace(removal).andExpect(status().isOk());
        assertThat(choices.findById(choiceId).orElseThrow().getState()).isFalse();
        quote(web).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error.code").value("INVALID_OPTIONS"));
        assertThat(data(mvc.perform(get("/app/users/orders/" + paid.path("id").asString() + "/receipt").session(web))))
                .isEqualTo(oldReceipt);
    }

    @Test
    void rejectsForeignAndDuplicateOptionIdsAndMalformedPricesWithoutPartialWrites() throws Exception {
        var initial = data(detail());
        ObjectNode invalid = writable().put("name", "변경 시도");
        ObjectNode group = (ObjectNode) invalid.at("/optionGroups/0");
        ObjectNode choice = (ObjectNode) group.at("/items/0");
        choice.put("id", UUID.randomUUID().toString());
        replace(invalid).andExpect(status().isBadRequest());
        choice.put("id", choiceId.toString());
        ((ArrayNode) group.path("items")).add(choice.deepCopy());
        replace(invalid).andExpect(status().isBadRequest());
        assertThat(data(detail())).isEqualTo(initial);
        replace(writable().put("sellPrice", 100.5)).andExpect(status().isBadRequest());
        replace(writable().put("sellPrice", -1)).andExpect(status().isBadRequest());
        replace(writable().put("sellPrice", "4950")).andExpect(status().isBadRequest());
        var missing = writable();
        missing.remove("imageUrl");
        replace(missing).andExpect(status().isBadRequest());
    }

    @Test
    void replacingOnlyAGroupImagePreservesOtherFieldsAndAnExistingQuote() throws Exception {
        var member = session(Role.USER);
        var quoted = data(quote(member).andExpect(status().isOk()));
        var before = data(detail());
        var expected = (ObjectNode) before.deepCopy();
        String next = "https://images.example.org/catalog/group-v2.png";
        ((ObjectNode) expected.at("/optionGroups/0")).put("imageUrl", next);
        var edit = writable();
        ((ObjectNode) edit.at("/optionGroups/0")).put("imageUrl", next);
        assertThat(data(replace(edit).andExpect(status().isOk()))).isEqualTo(expected);
        assertThat(data(mvc.perform(get("/app/menu/" + menuId)).andExpect(status().isOk()))).isEqualTo(expected);
        pay(member, false, quoted).andExpect(status().isCreated());
    }

    @Test
    void replacesAnEntireGroupWithNewIdsAndRejectsMovingAnExistingChoice() throws Exception {
        var original = writable();
        var replacement = original.deepCopy();
        var group = (ObjectNode) replacement.at("/optionGroups/0");
        group.remove("id");
        group.put("name", "원두");
        replace(replacement).andExpect(status().isBadRequest());
        assertThat(writable()).isEqualTo(original);
        var choice = (ObjectNode) group.at("/items/0");
        choice.remove("id");
        choice.put("name", "디카페인");
        var updated = data(replace(replacement).andExpect(status().isOk()));
        assertThat(UUID.fromString(updated.at("/optionGroups/0/id").asString())).isNotEqualTo(groupId);
        assertThat(UUID.fromString(updated.at("/optionGroups/0/items/0/id").asString())).isNotEqualTo(choiceId);
        assertThat(groups.findById(groupId).orElseThrow().getState()).isFalse();
        assertThat(data(mvc.perform(get("/app/menu/" + menuId)))).isEqualTo(updated);
    }

    @Test
    void soldOutBlocksExistingQuotesAndNewQuotesAcrossWebAndKiosk() throws Exception {
        var member = session(Role.USER);
        var guest = new MockHttpSession();
        var webQuote = data(quote(member).andExpect(status().isOk()));
        var kioskQuote = data(quote(guest).andExpect(status().isOk()));
        long before = orders.count();
        setStatus("SOLD_OUT").andExpect(status().isOk());
        mvc.perform(get("/app/menu/" + menuId)).andExpect(jsonPath("$.data.status").value("SOLD_OUT"));
        for (var rejected : List.of(quote(member), quote(guest), pay(member, false, webQuote), pay(guest, true, kioskQuote))) {
            rejected.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error.code").value("SOLD_OUT"));
        }
        assertThat(orders.count()).isEqualTo(before);
        setStatus("ON_SALE").andExpect(status().isOk());
        quote(guest).andExpect(status().isOk());
    }

    @Test
    void paymentWaitsForAnInFlightCatalogEditAndUsesItsCommittedStatus() throws Exception {
        var member = session(Role.USER);
        var oldQuote = data(quote(member).andExpect(status().isOk()));
        var changed = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var edit = pool.submit(() -> transactions.executeWithoutResult(tx -> {
                management.updateStatus(menuId, MenuStatus.SOLD_OUT);
                changed.countDown();
                try {
                    if (!commit.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Edit did not complete");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }));
            assertThat(changed.await(5, TimeUnit.SECONDS)).isTrue();
            var checkout = pool.submit(() -> pay(member, false, oldQuote));
            assertThat(org.assertj.core.api.Assertions.catchThrowable(() -> checkout.get(200, TimeUnit.MILLISECONDS)))
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            commit.countDown();
            edit.get(5, TimeUnit.SECONDS);
            checkout.get(5, TimeUnit.SECONDS).andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.error.code").value("SOLD_OUT"));
        } finally {
            commit.countDown();
            pool.shutdownNow();
        }
    }

    private MockHttpSession session(Role role) {
        var user = users.save(new User(UUID.randomUUID().toString(), "unused", "테스트", role));
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return session;
    }
    private ResultActions detail() throws Exception {
        return mvc.perform(get(ADMIN + "/" + menuId).session(admin)).andExpect(status().isOk());
    }
    private ObjectNode writable() throws Exception {
        ObjectNode node = (ObjectNode) data(detail());
        node.remove("id");
        node.remove("displayOrder");
        return node;
    }
    private ResultActions setStatus(String status) throws Exception {
        return write(patch(ADMIN + "/" + menuId + "/status"), admin, Map.of("status", status));
    }
    private ResultActions replace(ObjectNode body) throws Exception {
        return write(put(ADMIN + "/" + menuId), admin, body);
    }
    private ResultActions quote(MockHttpSession session) throws Exception {
        return write(post("/app/orders/quote"), session, Map.of("items", List.of(
                Map.of("menuId", menuId, "quantity", 2, "optionItemIds", List.of(choiceId)))));
    }
    private ResultActions pay(MockHttpSession session, boolean kiosk, JsonNode quote) throws Exception {
        var request = post(kiosk ? "/app/kiosk/orders" : "/app/users/orders").header("Idempotency-Key", UUID.randomUUID());
        if (kiosk) request.header("X-Kiosk-Key", "admin-menu-test");
        return write(request, session, Map.of("quoteId", quote.path("quoteId").asString(), "orderType", "TAKE_OUT",
                "payment", Map.of("method", "CREDIT_CARD"), "notification", Map.of("channel", "ORDER_NUMBER")));
    }
    private ResultActions write(MockHttpServletRequestBuilder request, MockHttpSession session, Object body) throws Exception {
        return mvc.perform(request.session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)));
    }
    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }
}
