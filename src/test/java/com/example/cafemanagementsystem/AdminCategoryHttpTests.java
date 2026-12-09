package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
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
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:category-http;MODE=MySQL;NON_KEYWORDS=USER")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AdminCategoryHttpTests {
    private static final String ADMIN = "/app/admin/category";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    private MockHttpSession admin;

    @BeforeEach
    void setUp() { admin = session(Role.ADMIN); }

    @Test
    void createsMovesRenamesAndWithdrawsWhileKeepingCategoryIds() throws Exception {
        String root = create("음료", null);
        String second = create("디저트", null);
        String child = create("시즌", root);
        create("시즌", second);
        write(put(ADMIN + "/" + child), node("시즌", second)).andExpect(status().isConflict());
        var moved = data(write(put(ADMIN + "/" + child), node("시즌 한정", second)).andExpect(status().isOk()));
        assertThat(moved.path("id").asString()).isEqualTo(child);
        assertThat(moved.path("parentId").asString()).isEqualTo(second);
        assertThat(data(mvc.perform(get("/app/category"))).valueStream().toList()).contains(moved);
        var removed = data(mvc.perform(delete(ADMIN + "/" + child).session(admin).with(csrf())).andExpect(status().isOk()));
        assertThat(removed.isNull()).isTrue();
        assertThat(data(mvc.perform(get("/app/category"))).valueStream().toList()).doesNotContain(moved);
        mvc.perform(delete(ADMIN + "/" + child).session(admin).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidParentsAndProtectsChildAndHiddenMenu() throws Exception {
        String root = create("보호 대상", null);
        String child = create("하위", root);
        for (String parent : List.of(root, child)) {
            write(put(ADMIN + "/" + root), node("보호 대상", parent)).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.error.code").value("CATEGORY_CYCLE"));
        }
        mvc.perform(delete(ADMIN + "/" + root).session(admin).with(csrf())).andExpect(status().isConflict());
        write(post(ADMIN), node("분류", UUID.randomUUID().toString())).andExpect(status().isNotFound());
        write(post(ADMIN), node("  ", null)).andExpect(status().isBadRequest());
        write(post(ADMIN), json.createObjectNode().put("categoryName", "부모 누락")).andExpect(status().isBadRequest());

        var hidden = (ObjectNode) json.readTree("""
                {"name":"준비 중인 음료","description":null,"imageUrl":null,"basePrice":2000,"sellPrice":2000,
                 "status":"HIDDEN","isPopular":false,"optionGroups":[]}
                """);
        hidden.put("categoryId", child);
        var menu = data(write(post("/app/admin/menu"), hidden).andExpect(status().isCreated()));
        mvc.perform(delete(ADMIN + "/" + child).session(admin).with(csrf())).andExpect(status().isConflict());
        mvc.perform(delete("/app/admin/menu/" + menu.path("id").asString()).session(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(delete(ADMIN + "/" + child).session(admin).with(csrf())).andExpect(status().isOk());
        mvc.perform(delete(ADMIN + "/" + root).session(admin).with(csrf())).andExpect(status().isOk());
    }

    @Test
    void requiresAdministratorAndCsrfForWrites() throws Exception {
        var body = node("권한 검사", null);
        mvc.perform(post(ADMIN).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(ADMIN).session(admin).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body)))
                .andExpect(status().isForbidden());
        for (Role role : List.of(Role.EMPLOYEE, Role.USER)) {
            mvc.perform(post(ADMIN).session(session(role)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body))).andExpect(status().isForbidden());
        }
    }

    @Test
    void serializesConcurrentRootRegistrations() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        var name = "동시 " + UUID.randomUUID();
        var body = node(name, null);
        Callable<Integer> submit = () -> {
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
            return write(post(ADMIN), body).andReturn().getResponse().getStatus();
        };
        try {
            var first = pool.submit(submit);
            var second = pool.submit(submit);
            start.countDown();
            assertThat(List.of(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
            assertThat(data(mvc.perform(get("/app/category"))).valueStream()
                    .filter(c -> name.equals(c.path("categoryName").asString())).count()).isOne();
        } finally {
            pool.shutdownNow();
        }
    }

    private String create(String name, String parent) throws Exception {
        var result = data(write(post(ADMIN), node(name, parent)).andExpect(status().isCreated()));
        assertThat(result.path("categoryName").asString()).isEqualTo(name);
        if (parent == null) assertThat(result.path("parentId").isNull()).isTrue();
        else assertThat(result.path("parentId").asString()).isEqualTo(parent);
        return result.path("id").asString();
    }

    private ObjectNode node(String name, String parent) {
        var node = json.createObjectNode().put("categoryName", name);
        if (parent == null) node.putNull("parentId");
        else node.put("parentId", parent);
        return node;
    }

    private ResultActions write(MockHttpServletRequestBuilder request, JsonNode body) throws Exception {
        return mvc.perform(request.session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body)));
    }

    private JsonNode data(ResultActions actions) throws Exception {
        return json.readTree(actions.andReturn().getResponse().getContentAsByteArray()).path("data");
    }

    private MockHttpSession session(Role role) {
        var user = users.save(new User(UUID.randomUUID().toString(), "unused", "테스트", role));
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return session;
    }
}
