package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.menu.entity.Category;
import com.example.cafemanagementsystem.domains.menu.repository.CategoryRepository;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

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

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:menu-lifecycle;MODE=MySQL;NON_KEYWORDS=USER",
        "cafe.kiosk.key=lifecycle-test"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminMenuLifecycleHttpTests {
    private static final String ADMIN = "/app/admin/menu";
    private static final String SORT = ADMIN + "/display-order";
    private static final String KIOSK = "/app/kiosk/orders";
    private static final String WEB = "/app/users/orders";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;

    private MockHttpSession admin;
    private String category;

    @BeforeEach
    void setUp() {
        admin = session(Role.ADMIN);
        category = newCategory();
    }

    @Test
    void appendsAnOptionMenuAndReturnsTheSameOrderForEachPublicCatalogReader() throws Exception {
        String first = create("아메리카노").path("id").asString();
        var hidden = data(write(post(ADMIN), admin, menu("준비 중").put("status", "HIDDEN")).andExpect(status().isCreated()));
        String hiddenId = hidden.path("id").asString();
        var newMenu = create("말차 라테");
        String latte = newMenu.path("id").asString();
        assertThat(UUID.fromString(newMenu.at("/optionGroups/0/id").asString())).isNotNull();
        assertThat(UUID.fromString(newMenu.at("/optionGroups/0/items/0/id").asString())).isNotNull();
        assertThat(newMenu.path("displayOrder").asLong()).isGreaterThan(hidden.path("displayOrder").asLong());
        assertThat(data(mvc.perform(get("/app/menu/" + latte)).andExpect(status().isOk()))).isEqualTo(newMenu);
        assertThat(ids(data(adminList()))).containsExactly(first, hiddenId, latte);

        var order = List.of(latte, hiddenId, first);
        var response = data(reorder(order).andExpect(status().isOk()));
        assertThat(ids(response)).isEqualTo(order);
        assertThat(response.valueStream().map(node -> node.path("displayOrder").asLong()).toList()).isSorted().doesNotHaveDuplicates();
        assertThat(ids(data(adminList()))).isEqualTo(order);
        for (var reader : List.of(new MockHttpSession(), session(Role.USER))) {
            assertThat(ids(data(mvc.perform(get("/app/menu").param("categoryId", category).session(reader))
                    .andExpect(status().isOk())))).containsExactly(latte, first);
        }
    }

    @Test
    void rejectsUnownedCreateIdsAndLeavesNoPartialMenu() throws Exception {
        var payload = menu("말차 라테");
        var group = (ObjectNode) payload.at("/optionGroups/0");
        group.put("id", UUID.randomUUID().toString());
        write(post(ADMIN), admin, payload).andExpect(status().isBadRequest());
        group.remove("id");
        ((ObjectNode) group.at("/items/0")).put("id", UUID.randomUUID().toString());
        write(post(ADMIN), admin, payload).andExpect(status().isBadRequest());
        write(post(ADMIN), admin, menu("상품").put("categoryId", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
        assertThat(ids(data(adminList()))).isEmpty();
    }

    @Test
    void rejectsDuplicateMalformedAndStaleReordersWithoutChangingTheOriginalList() throws Exception {
        String first = create("산미 블렌드").path("id").asString();
        String second = create("고소한 블렌드").path("id").asString();
        var hidden = menu("숨김").put("status", "HIDDEN");
        String hiddenId = data(write(post(ADMIN), admin, hidden).andExpect(status().isCreated())).path("id").asString();
        String deleted = create("판매 종료").path("id").asString();
        remove(deleted).andExpect(status().isOk());
        String other = data(write(post(ADMIN), admin, menu("다른 카테고리").put("categoryId", newCategory()))
                .andExpect(status().isCreated())).path("id").asString();
        var original = data(adminList());

        reorder(List.of(second, first, first)).andExpect(status().isBadRequest());
        reorder(List.of(second, first, "wrong-id")).andExpect(status().isBadRequest());
        for (List<String> invalid : List.of(List.of(second, first), List.of(second, first, deleted),
                List.of(second, first, other), List.of(second, first, hiddenId, UUID.randomUUID().toString()))) {
            reorder(invalid).andExpect(status().isConflict());
        }
        assertThat(data(adminList())).isEqualTo(original);
    }

    @Test
    void createReorderAndWithdrawalRequireAdminAndCsrf() throws Exception {
        String id = create("관리자 전용").path("id").asString();
        var sort = Map.of("categoryId", category, "menuIds", List.of(id));
        for (var role : List.of(Role.USER, Role.EMPLOYEE)) {
            var denied = session(role);
            write(post(ADMIN), denied, menu("금지")).andExpect(status().isForbidden());
            write(put(SORT), denied, sort).andExpect(status().isForbidden());
            mvc.perform(delete(ADMIN + "/" + id).session(denied).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(post(ADMIN).session(admin).contentType(MediaType.APPLICATION_JSON).content(menu("금지").toString()))
                .andExpect(status().isForbidden());
        mvc.perform(put(SORT).session(admin).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(sort)))
                .andExpect(status().isForbidden());
        mvc.perform(delete(ADMIN + "/" + id).session(admin)).andExpect(status().isForbidden());
        assertThat(ids(data(adminList()))).containsExactly(id);
    }

    @Test
    void withdrawalRejectsNewOrdersAndPreservesMemberAndKioskReceipts() throws Exception {
        var menu = create("말차 라테");
        String menuId = menu.path("id").asString();
        String optionId = menu.at("/optionGroups/0/items/0/id").asString();
        var selection = Map.of("items", List.of(Map.of("menuId", menuId, "quantity", 2, "optionItemIds", List.of(optionId))));
        var member = session(Role.USER);
        var guest = new MockHttpSession();
        var webOrder = pay(member, WEB, quote(member, selection)).andExpect(status().isCreated());
        var kioskOrder = pay(guest, KIOSK, quote(guest, selection)).andExpect(status().isCreated());
        String webPath = WEB + "/" + data(webOrder).path("id").asString() + "/receipt";
        String kioskPath = KIOSK + "/" + data(kioskOrder).path("id").asString() + "/receipt";
        var webReceipt = receipt(member, webPath);
        var kioskReceipt = receipt(guest, kioskPath);
        for (var original : List.of(webReceipt, kioskReceipt)) {
            assertThat(original.at("/order/payment/amount").asLong()).isEqualTo(11200);
            assertThat(original.at("/order/items/0/selectedOptions/0/optionItemName").asString()).isEqualTo("귀리 우유");
            assertThat(original.at("/order/items/0/quantity").asInt()).isEqualTo(2);
        }
        var oldWebQuote = quote(member, selection);
        var oldKioskQuote = quote(guest, selection);

        var removed = data(remove(menuId).andExpect(status().isOk()));
        assertThat(removed.isNull()).isTrue();
        assertThat(ids(data(adminList()))).isEmpty();
        assertThat(ids(data(mvc.perform(get("/app/menu").param("categoryId", category))))).isEmpty();
        assertThat(ids(data(mvc.perform(get("/app/menu/popular").param("limit", "100"))))).doesNotContain(menuId);
        mvc.perform(get(ADMIN + "/" + menuId).session(admin)).andExpect(status().isNotFound());
        mvc.perform(get("/app/menu/" + menuId)).andExpect(status().isNotFound());
        remove(menuId).andExpect(status().isNotFound());
        for (var rejected : List.of(write(post("/app/orders/quote"), member, selection), write(post("/app/orders/quote"), guest, selection),
                pay(member, WEB, oldWebQuote), pay(guest, KIOSK, oldKioskQuote))) {
            rejected.andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.error.code").value("MENU_UNAVAILABLE"));
        }
        assertThat(receipt(member, webPath)).isEqualTo(webReceipt);
        assertThat(receipt(guest, kioskPath)).isEqualTo(kioskReceipt);
        var history = data(mvc.perform(get(WEB).session(member)).andExpect(status().isOk()));
        assertThat(ids(history.path("items"))).containsExactly(webReceipt.at("/order/id").asString());
    }

    @Test
    void concurrentCreatesAppendAtDistinctPositionsInOneCategory() throws Exception {
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var existing = create("기존 메뉴");
            Callable<JsonNode> submit = () -> {
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Registration did not start");
                return create("동시 등록 메뉴");
            };
            var first = pool.submit(submit);
            var second = pool.submit(submit);
            start.countDown();
            var a = first.get(10, TimeUnit.SECONDS);
            var b = second.get(10, TimeUnit.SECONDS);
            assertThat(a.path("displayOrder").asLong()).isNotEqualTo(b.path("displayOrder").asLong());
            var listed = data(adminList());
            assertThat(ids(listed)).containsExactlyInAnyOrder(existing.path("id").asString(),
                    a.path("id").asString(), b.path("id").asString());
            assertThat(listed.get(0).path("id")).isEqualTo(existing.path("id"));
        } finally {
            pool.shutdownNow();
        }
    }

    private String newCategory() {
        return categories.save(Category.builder().categoryName("음료-" + UUID.randomUUID()).build()).getId().toString();
    }
    private MockHttpSession session(Role role) {
        var account = users.save(new User(UUID.randomUUID().toString(), "unused", "테스트", role));
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, account.getId().toString());
        return session;
    }
    private ObjectNode menu(String name) {
        var body = (ObjectNode) json.readTree("""
                {"name":"","description":null,"imageUrl":null,"basePrice":5500,"sellPrice":5100,
                 "status":"ON_SALE","isPopular":true,"optionGroups":[{"name":"우유","description":null,
                 "imageUrl":null,"required":true,"multiple":false,"items":[{"name":"귀리 우유",
                 "description":null,"imageUrl":null,"basePrice":500,"sellPrice":500}]}]}
                """);
        return body.put("categoryId", category).put("name", name);
    }
    private JsonNode create(String name) throws Exception {
        return data(write(post(ADMIN), admin, menu(name)).andExpect(status().isCreated()));
    }
    private ResultActions remove(String id) throws Exception {
        return mvc.perform(delete(ADMIN + "/" + id).session(admin).with(csrf()));
    }
    private ResultActions reorder(List<String> ids) throws Exception {
        return write(put(SORT), admin, Map.of("categoryId", category, "menuIds", ids));
    }
    private ResultActions adminList() throws Exception {
        return mvc.perform(get(ADMIN).session(admin).param("categoryId", category)).andExpect(status().isOk());
    }
    private JsonNode quote(MockHttpSession session, Object selection) throws Exception {
        return data(write(post("/app/orders/quote"), session, selection).andExpect(status().isOk()));
    }
    private ResultActions pay(MockHttpSession session, String channel, JsonNode quote) throws Exception {
        var request = post(channel).header("Idempotency-Key", UUID.randomUUID());
        if (channel.equals(KIOSK)) request.header("X-Kiosk-Key", "lifecycle-test");
        return write(request, session, Map.of("quoteId", quote.path("quoteId").asString(), "orderType", "TAKE_OUT",
                "payment", Map.of("method", "CREDIT_CARD"), "notification", Map.of("channel", "ORDER_NUMBER")));
    }
    private JsonNode receipt(MockHttpSession session, String path) throws Exception {
        var request = get(path).session(session);
        if (path.startsWith(KIOSK + "/")) request.header("X-Kiosk-Key", "lifecycle-test");
        return data(mvc.perform(request).andExpect(status().isOk()));
    }
    private ResultActions write(MockHttpServletRequestBuilder request, MockHttpSession session, Object body) throws Exception {
        return mvc.perform(request.session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body)));
    }
    private JsonNode data(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray()).path("data");
    }
    private static List<String> ids(JsonNode menus) {
        return menus.valueStream().map(menu -> menu.path("id").asString()).toList();
    }
}
