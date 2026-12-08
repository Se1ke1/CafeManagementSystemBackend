package com.example.cafemanagementsystem;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:public-menu-tests;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER")
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Sql(statements = {"delete from menu_option_item", "delete from menu_option", "delete from menu_item",
        "delete from category"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class PublicMenuHttpTests {
    private static final String MENU = "/app/menu";
    private static final String POPULAR = MENU + "/popular";
    private static final String CATEGORIES = "/app/category";
    private static final UUID COFFEE = id(1);
    private static final UUID TEA = id(2);
    private static final UUID RETIRED = id(3);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void categoriesExposeOnlyActiveRowsWithFlatParentIds() throws Exception {
        category(COFFEE, "Drinks", null, true);
        category(TEA, "Tea", COFFEE, true);
        category(RETIRED, "Retired", null, false);

        success(get(CATEGORIES))
                .andExpect(content().json("""
                        {"data":[{"id":"%s","categoryName":"Drinks","parentId":null},
                                 {"id":"%s","categoryName":"Tea","parentId":"%s"}]}
                        """.formatted(COFFEE, TEA, COFFEE), JsonCompareMode.LENIENT))
                .andExpect(jsonPath("$.data[0].length()").value(3))
                .andExpect(jsonPath("$.data[1].length()").value(3));
    }

    @Test
    void guestCanFilterAndReadVisibleMenusInDisplayOrderThenIdOrder() throws Exception {
        category(COFFEE, "Coffee", null, true);
        category(TEA, "Tea", null, true);
        category(RETIRED, "Retired", null, false);
        menu(13, COFFEE, "Latte", "ON_SALE", false, 2, true);
        menu(12, COFFEE, "Mocha", "SOLD_OUT", true, 1, true);
        menu(11, COFFEE, "Americano", "ON_SALE", false, 1, true);
        menu(14, TEA, "Tea", "ON_SALE", true, 3, true);
        menu(15, COFFEE, "Hidden", "HIDDEN", true, 0, true);
        menu(16, COFFEE, "Deleted", "ON_SALE", true, 0, false);
        menu(17, RETIRED, "Retired", "ON_SALE", true, 0, true);

        success(get(MENU)).andExpect(jsonPath("$.data[*].name", contains("Americano", "Mocha", "Latte", "Tea")));
        success(get(MENU).param("categoryId", COFFEE.toString()))
                .andExpect(jsonPath("$.data[*].id", contains(id(11).toString(), id(12).toString(), id(13).toString())))
                .andExpect(jsonPath("$.data[1].status").value("SOLD_OUT"));
        success(get(MENU).param("categoryId", TEA.toString()))
                .andExpect(content().json("""
                        {"success":true,"data":[{"id":"%s","categoryId":"%s","name":"Tea",
                         "imageUrl":null,"basePrice":5000,"sellPrice":4200,"status":"ON_SALE",
                         "isPopular":true,"displayOrder":3}],"error":null}
                        """.formatted(id(14), TEA), JsonCompareMode.STRICT));
        success(get(POPULAR)).andExpect(jsonPath("$.data[*].name", contains("Mocha", "Tea")));
        for (UUID categoryId : new UUID[]{RETIRED, id(99)}) {
            success(get(MENU).param("categoryId", categoryId.toString())).andExpect(jsonPath("$.data").isEmpty());
        }
        for (int unavailable : new int[]{15, 16, 17, 99}) {
            failure(get(MENU + "/{id}", id(unavailable)), 404, "NOT_FOUND");
        }
    }

    @Test
    void popularAppliesTheLimitAfterFilteringAndSorting() throws Exception {
        category(COFFEE, "Coffee", null, true);
        menu(10, COFFEE, "Unfeatured", "ON_SALE", false, 0, true);
        for (int index = 6; index >= 1; index--) {
            menu(10 + index, COFFEE, "Featured " + index, "ON_SALE", true, 7 - index, true);
        }

        success(get(POPULAR)).andExpect(jsonPath("$.data[*].name",
                contains("Featured 6", "Featured 5", "Featured 4", "Featured 3", "Featured 2")));
        success(get(POPULAR).param("limit", "1"))
                .andExpect(jsonPath("$.data[*].name", contains("Featured 6")));
        success(get(POPULAR).param("limit", "100")).andExpect(jsonPath("$.data.length()").value(6));
    }

    @Test
    void detailReturnsMenuAndOptionPricesImagesAndSelectionRulesInStableOrder() throws Exception {
        category(COFFEE, "Coffee", null, true);
        menu(10, COFFEE, "Latte", "SOLD_OUT", true, 4, true);
        menu(11, COFFEE, "Cold brew", "ON_SALE", false, 5, true);
        jdbc.update("update menu_item set description = 'Espresso and milk', image_url = '/latte.jpg' where id = ?", id(10));
        group(22, 10, "Extras", null, null, false, true, true);
        group(21, 10, "Milk", "Pick one", "/milk.jpg", true, false, true);
        group(23, 10, "Old group", null, null, false, false, false);
        group(24, 10, "Retired choices", null, null, false, false, true);
        group(25, 11, "Ice", null, null, false, false, true);
        choice(33, 22, "Extra shot", null, null, 700, 600, true);
        choice(32, 21, "Skim", null, null, -200, -100, true);
        choice(31, 21, "Oat", "Oat milk", "/oat.jpg", 600, 350, true);
        choice(34, 21, "Old milk", null, null, 0, 0, false);
        choice(35, 23, "Old choice", null, null, 0, 0, true);
        choice(36, 24, "Deleted choice", null, null, 0, 0, false);
        choice(37, 25, "Less ice", null, null, 0, 0, true);

        success(get(POPULAR)).andExpect(jsonPath("$.data[0].imageUrl").value("/latte.jpg"));
        success(get(MENU + "/{id}", id(10))).andExpect(content().json("""
                {"success":true,"error":null,"data":{
                  "id":"%s","categoryId":"%s","name":"Latte","description":"Espresso and milk","imageUrl":"/latte.jpg",
                  "basePrice":5000,"sellPrice":4200,"status":"SOLD_OUT","isPopular":true,"displayOrder":4,
                  "optionGroups":[
                    {"id":"%s","name":"Milk","description":"Pick one","imageUrl":"/milk.jpg","required":true,"multiple":false,
                     "items":[{"id":"%s","name":"Oat","description":"Oat milk","imageUrl":"/oat.jpg","basePrice":600,"sellPrice":350},
                              {"id":"%s","name":"Skim","description":null,"imageUrl":null,"basePrice":-200,"sellPrice":-100}]},
                    {"id":"%s","name":"Extras","description":null,"imageUrl":null,"required":false,"multiple":true,
                     "items":[{"id":"%s","name":"Extra shot","description":null,"imageUrl":null,"basePrice":700,"sellPrice":600}]}
                  ]}}
                """.formatted(id(10), COFFEE, id(21), id(31), id(32), id(22), id(33)), JsonCompareMode.STRICT));
    }

    @Test
    void emptyCatalogAndMenuWithoutOptionsUseEmptyArrays() throws Exception {
        for (String endpoint : new String[]{CATEGORIES, MENU, POPULAR}) {
            success(get(endpoint)).andExpect(content().json("""
                    {"success":true,"data":[],"error":null}
                    """, JsonCompareMode.STRICT));
        }
        category(COFFEE, "Coffee", null, true);
        menu(10, COFFEE, "Espresso", "ON_SALE", false, 0, true);
        success(get(MENU + "/{id}", id(10)))
                .andExpect(jsonPath("$.data.description").hasJsonPath())
                .andExpect(jsonPath("$.data.description").value(nullValue()))
                .andExpect(jsonPath("$.data.optionGroups").isArray())
                .andExpect(jsonPath("$.data.optionGroups").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "1-1-1-1-1"})
    void malformedMenuAndCategoryUuidsReturnBadRequest(String invalid) throws Exception {
        failure(get(MENU + "/{id}", invalid), 400, "BAD_REQUEST");
        failure(get(MENU).param("categoryId", invalid), 400, "BAD_REQUEST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "101", "many", "1.5"})
    void invalidPopularLimitsReturnBadRequest(String invalid) throws Exception {
        failure(get(POPULAR).param("limit", invalid), 400, "BAD_REQUEST");
    }

    private ResultActions success(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.error").hasJsonPath())
                .andExpect(jsonPath("$.error").value(nullValue()));
    }

    private void failure(MockHttpServletRequestBuilder request, int statusCode, String code) throws Exception {
        mvc.perform(request).andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").hasJsonPath())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value(code))
                .andExpect(jsonPath("$.error.message").isNotEmpty());
    }

    private static UUID id(int number) {
        return UUID.fromString("00000000-0000-4000-8000-%012d".formatted(number));
    }

    private void category(UUID id, String name, UUID parentId, boolean active) {
        jdbc.update("""
                insert into category (id, category_name, upper_category, state, created_at, updated_at)
                values (?, ?, ?, ?, current_timestamp, current_timestamp)
                """, id, name, parentId, active);
    }

    private void menu(int number, UUID categoryId, String name, String status, boolean popular, int order, boolean active) {
        jdbc.update("""
                insert into menu_item (id, category_id, name, base_price, sell_price, status, is_popular,
                                       display_order, state, created_at, updated_at)
                values (?, ?, ?, 5000, 4200, ?, ?, ?, ?, current_timestamp, current_timestamp)
                """, id(number), categoryId, name, status, popular, order, active);
    }

    private void group(int number, int menu, String name, String description, String image, boolean required,
                       boolean multiple, boolean active) {
        jdbc.update("""
                insert into menu_option (id, menu_item_id, option_name, option_description, option_image_url,
                                         is_required, is_multiple, state, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, current_timestamp, current_timestamp)
                """, id(number), id(menu), name, description, image, required, multiple, active);
    }

    private void choice(int number, int group, String name, String description, String image, int basePrice,
                        int sellPrice, boolean active) {
        jdbc.update("""
                insert into menu_option_item (id, menu_option_id, item_name, item_description, item_image_url,
                                              base_price, sell_price, state, created_at, updated_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, current_timestamp, current_timestamp)
                """, id(number), id(group), name, description, image, basePrice, sellPrice, active);
    }
}
