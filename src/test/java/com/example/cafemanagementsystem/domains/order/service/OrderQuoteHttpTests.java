package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.cart.payload.CartPayload.CartItemInput;
import com.example.cafemanagementsystem.domains.cart.service.CatalogPricingService;
import com.example.cafemanagementsystem.domains.menu.entity.*;
import com.example.cafemanagementsystem.domains.menu.repository.*;
import com.example.cafemanagementsystem.domains.order.repository.OrderRepository;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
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
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:quote-tests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER")
@ActiveProfiles("local")
@AutoConfigureMockMvc
class OrderQuoteHttpTests {
    private static final String QUOTE = "/app/orders/quote";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired CategoryRepository categories;
    @Autowired MenuItemRepository menus;
    @Autowired MenuOptionRepository groups;
    @Autowired MenuOptionItemRepository choices;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    @Autowired SessionQuoteStore quotes;
    @Autowired CatalogPricingService catalogPricing;

    private final MockHttpSession session = new MockHttpSession();
    private Category category;
    private MenuItem latte;
    private MenuOption milk;
    private UUID oat, skim, shot;

    @BeforeEach
    void catalog() {
        category = categories.save(Category.builder().categoryName("Drinks").build());
        latte = menu("Latte", 5000, 4200);
        milk = group(latte, "Milk", true);
        oat = choice(milk, "Oat", 500, 250);
        skim = choice(milk, "Skim", -200, -100);
        shot = choice(group(latte, "Extras", false), "Shot", 600, 300);
    }

    @Test
    void guestQuoteMergesEquivalentSelectionsAndSnapshotsBothPricesForFiveMinutes() throws Exception {
        var cookie = menu("Cookie", 3000, 2800);
        var items = List.of(item(latte, 1, skim, shot), item(cookie, 1), item(latte, 2, shot, skim));
        String csrfResponse = mvc.perform(get("/app/csrf").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String header = JsonPath.read(csrfResponse, "$.data.headerName");
        String token = JsonPath.read(csrfResponse, "$.data.token");
        long orderCount = orders.count();
        Instant before = Instant.now();
        String body = mvc.perform(post(QUOTE).session(session).header(header, token)
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("items", items))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].menuName").value("Latte"))
                .andExpect(jsonPath("$.data.items[0].quantity").value(3))
                .andExpect(jsonPath("$.data.items[0].basePrice").value(5000))
                .andExpect(jsonPath("$.data.items[0].sellPrice").value(4200))
                .andExpect(jsonPath("$.data.items[0].selectedOptions.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].unitBaseAmount").value(5400))
                .andExpect(jsonPath("$.data.items[0].unitSellAmount").value(4400))
                .andExpect(jsonPath("$.data.items[0].lineBaseAmount").value(16200))
                .andExpect(jsonPath("$.data.items[0].lineSellAmount").value(13200))
                .andExpect(jsonPath("$.data.totalBaseAmount").value(19200))
                .andExpect(jsonPath("$.data.totalSellAmount").value(16000))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(body, "$.data.quoteId"));
        var snapshot = quotes.findActive(session, id).orElseThrow();
        assertThat(Instant.parse(JsonPath.read(body, "$.data.expiresAt"))).isEqualTo(snapshot.quote().expiresAt());
        assertThat(snapshot.quote().expiresAt()).isBetween(before.plusSeconds(300), Instant.now().plusSeconds(300));
        assertThat(snapshot.quote().items().get(0).selectedOptions())
                .anySatisfy(option -> {
                    assertThat(option.optionItemId()).isEqualTo(skim);
                    assertThat(option.groupName()).isEqualTo("Milk");
                    assertThat(option.optionItemName()).isEqualTo("Skim");
                    assertThat(option.basePrice()).isEqualTo(-200);
                    assertThat(option.sellPrice()).isEqualTo(-100);
                });
        assertThat(snapshot.memberId()).isNull();
        assertThat(quotes.findActive(new MockHttpSession(), id)).isEmpty();

        jdbc.update("update menu_item set sell_price = 5200 where id = ?", latte.getId());
        submit(Map.of("items", items)).andExpect(status().isOk()).andExpect(jsonPath("$.data.totalSellAmount").value(19000));
        assertThat(quotes.findActive(session, id).orElseThrow().quote().totalSellAmount()).isEqualTo(16000);
        var atExpiry = new SessionQuoteStore(Clock.fixed(snapshot.quote().expiresAt(), ZoneOffset.UTC));
        assertThat(atExpiry.findActive(session, id)).isEmpty();
        assertThat(orders.count()).isEqualTo(orderCount);
    }

    @Test
    void preservesIssuedQuotesWhenSessionIsFullAndRecoversCapacityAtExpiry() throws Exception {
        var items = List.of(item(latte, 1, oat));
        var cart = catalogPricing.view(0, catalogPricing.price(items, Map.of()));
        Instant issuedAt = Instant.now();
        var fixedStore = new SessionQuoteStore(Clock.fixed(issuedAt, ZoneOffset.UTC));
        var first = fixedStore.issue(session, cart, null, null);
        for (int i = 1; i < 64; i++) fixedStore.issue(session, cart, null, null);
        submit(Map.of("items", items)).andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("TOO_MANY_REQUESTS"));
        assertThat(quotes.findActive(session, first.quoteId())).isPresent();
        var atExpiry = new SessionQuoteStore(Clock.fixed(first.expiresAt(), ZoneOffset.UTC));
        var renewed = atExpiry.issue(session, cart, null, null);
        assertThat(atExpiry.findActive(session, first.quoteId())).isEmpty();
        assertThat(atExpiry.findActive(session, renewed.quoteId())).isPresent();
    }

    @Test
    void quoteRequiresCsrfAndOnlyMembersCanUseStoredCarts() throws Exception {
        var items = List.of(item(latte, 1, oat));
        mvc.perform(post(QUOTE).session(session).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("items", items))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error.code").value("CSRF_INVALID"));
        submit(Map.of("items", items, "cartVersion", 0)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        var member = users.save(new User(UUID.randomUUID().toString(), "unused", "Member", Role.USER));
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, member.getId().toString());
        var response = submit(Map.of("items", items)).andExpect(status().isOk()).andReturn().getResponse();
        UUID id = UUID.fromString(JsonPath.read(response.getContentAsString(), "$.data.quoteId"));
        var snapshot = quotes.findActive(session, id).orElseThrow();
        assertThat(snapshot.memberId()).isEqualTo(member.getId());
        assertThat(snapshot.cartVersion()).isNull();
    }

    @Test
    void rejectsUnknownForeignDuplicateRetiredAndInvalidGroupSelections() throws Exception {
        UUID foreign = choice(group(menu("Coffee", 2000, 1500), "Size", true), "Large", 300, 200);
        for (CartItemInput invalid : List.of(item(latte, 1), item(latte, 1, oat, skim), item(latte, 1, oat, oat),
                item(latte, 1, oat, foreign), item(latte, 1, UUID.randomUUID()))) {
            failure(invalid, "INVALID_OPTIONS");
        }
        jdbc.update("update menu_option_item set state = false where id = ?", oat);
        failure(item(latte, 1, oat), "INVALID_OPTIONS");
        jdbc.update("update menu_option set state = false where id = ?", milk.getId());
        failure(item(latte, 1, skim), "INVALID_OPTIONS");
        submit(Map.of("items", List.of(item(latte, 1)))).andExpect(status().isOk());
    }

    @Test
    void enforcesRequiredMultipleAndOptionalSingleGroupCardinality() throws Exception {
        jdbc.update("update menu_option set is_multiple = true where id = ?", milk.getId());
        var ice = groups.save(MenuOption.builder().menuItem(latte).optionName("Ice").build());
        var cold = choice(ice, "Cold", 0, 0);
        var iced = choice(ice, "Iced", 0, 0);
        failure(item(latte, 1, cold), "INVALID_OPTIONS");
        failure(item(latte, 1, skim, cold, iced), "INVALID_OPTIONS");
        submit(Map.of("items", List.of(item(latte, 1, skim, oat)))).andExpect(status().isOk());
        submit(Map.of("items", List.of(item(latte, 1, skim, oat, cold)))).andExpect(status().isOk());
    }

    @Test
    void rejectsSoldOutHiddenAndRetiredMenuAndCategory() throws Exception {
        var selection = item(latte, 1, oat);
        jdbc.update("update menu_item set status = 'SOLD_OUT' where id = ?", latte.getId());
        failure(selection, "SOLD_OUT");
        jdbc.update("update menu_item set status = 'HIDDEN' where id = ?", latte.getId());
        failure(selection, "MENU_UNAVAILABLE");
        jdbc.update("update menu_item set status = 'ON_SALE', state = false where id = ?", latte.getId());
        failure(selection, "MENU_UNAVAILABLE");
        jdbc.update("update menu_item set state = true where id = ?", latte.getId());
        jdbc.update("update category set state = false where id = ?", category.getId());
        failure(selection, "MENU_UNAVAILABLE");
    }

    @Test
    void rejectsForgedPricesNonintegerQuantityMalformedIdsAndExcessCombinedQuantity() throws Exception {
        String line = "{\"menuId\":\"" + latte.getId() + "\",\"optionItemIds\":[\"" + oat + "\"],\"quantity\":";
        for (String quantity : List.of("1.5", "\"1\"", "0", "-1", "100", "1,\"sellPrice\":1")) {
            rejectBody("{\"items\":[" + line + quantity + "}]}");
        }
        rejectBody("{\"items\":[]}");
        rejectBody("{\"items\":[null]}");
        rejectBody("{\"items\":[" + line + "1}],\"totalSellAmount\":1}");
        rejectBody("{\"items\":[" + line + "1}],\"cartVersion\":0.5}");
        rejectBody("{\"items\":[{\"menuId\":\"1-1-1-1-1\",\"quantity\":1,\"optionItemIds\":[]}]}");
        submit(Map.of("items", List.of(item(latte, 99, skim), item(latte, 1, skim))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
        submit(Map.of("items", List.of(item(latte, 99, skim), item(latte, 1, oat))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items.length()").value(2));
    }

    @Test
    void rejectsNegativeUnitPriceAndTotalsOutsideSafeJsonIntegerRange() throws Exception {
        var discounted = choice(milk, "Discount", -10000, 100);
        failure(item(latte, 1, discounted), "INVALID_OPTIONS");
        var expensive = menu("Expensive", 9_007_199_254_740_991L, 0);
        submit(Map.of("items", List.of(item(expensive, 1)))).andExpect(status().isOk());
        failure(item(expensive, 99), "INVALID_OPTIONS");
        submit(Map.of("items", List.of(item(expensive, 1), item(latte, 1, oat))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
    }

    private ResultActions submit(Object body) throws Exception {
        return mvc.perform(post(QUOTE).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private void failure(CartItemInput item, String code) throws Exception {
        submit(Map.of("items", List.of(item))).andExpect(status().is(422)).andExpect(jsonPath("$.error.code").value(code));
    }

    private void rejectBody(String body) throws Exception {
        mvc.perform(post(QUOTE).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
    }

    private MenuItem menu(String name, long base, long sell) {
        return menus.save(MenuItem.builder().category(category).name(name).basePrice(base).sellPrice(sell).build());
    }

    private MenuOption group(MenuItem menu, String name, boolean required) {
        return groups.save(MenuOption.builder().menuItem(menu).optionName(name).required(required).multiple(!required).build());
    }

    private UUID choice(MenuOption group, String name, long base, long sell) {
        return choices.save(MenuOptionItem.builder().option(group).itemName(name).basePrice(base).sellPrice(sell).build()).getId();
    }

    private CartItemInput item(MenuItem menu, int quantity, UUID... options) {
        return new CartItemInput(menu.getId(), quantity, List.of(options));
    }
}
