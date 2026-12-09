package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:staff-account-list;MODE=MySQL;NON_KEYWORDS=USER")
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Transactional
class StaffAccountListHttpTests {
    private static final String ACCOUNTS = "/app/admin/accounts";

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @Test
    void listsOnlyActiveStaffAndKeepsOnlyPublicAccountFields() throws Exception {
        var owner = create("owner", Role.ADMIN);
        var admin = session(owner);
        var worker = create("employee", Role.EMPLOYEE);
        create("customer", Role.USER);
        create("former", Role.EMPLOYEE).deactivate();

        mvc.perform(get(ACCOUNTS).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].username", containsInAnyOrder("owner", "employee")))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
        mvc.perform(get(ACCOUNTS).session(admin).param("role", "EMPLOYEE"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"success":true,"data":{"items":[{
                         "id":"%s","username":"employee","name":"employee","role":"EMPLOYEE"
                        }],"nextCursor":null},"error":null}
                        """.formatted(worker.getId()), JsonCompareMode.STRICT));
        mvc.perform(get(ACCOUNTS).session(admin).param("role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].username", contains("owner")));
    }

    @Test
    void nextPageStillWorksWhenTheLastAccountOnThePreviousPageIsDeactivated() throws Exception {
        var admin = session(create("owner", Role.ADMIN));
        var workers = List.of(create("first", Role.EMPLOYEE), create("second", Role.EMPLOYEE)).stream()
                .sorted(Comparator.comparing(user -> user.getId().toString())).toList();

        String page = mvc.perform(get(ACCOUNTS).session(admin).param("role", "EMPLOYEE").param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", contains(workers.get(0).getId().toString())))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(page, "$.data.nextCursor");
        workers.get(0).deactivate();

        mvc.perform(get(ACCOUNTS).session(admin).param("role", "EMPLOYEE").param("limit", "1").param("cursor", cursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[*].id", contains(workers.get(1).getId().toString())))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }

    @Test
    void enforcesDefaultPageSizeAndQueryBounds() throws Exception {
        var admin = session(create("owner", Role.ADMIN));
        for (int i = 0; i < 20; i++) {
            create("employee-" + i, Role.EMPLOYEE);
        }
        mvc.perform(get(ACCOUNTS).session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(20))
                .andExpect(jsonPath("$.data.nextCursor").isString());
        mvc.perform(get(ACCOUNTS).session(admin).param("limit", "100")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(21))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
        for (var query : List.of("limit=0", "limit=101", "limit=invalid", "cursor=invalid",
                "role=USER", "role=GUEST", "role=UNKNOWN")) {
            mvc.perform(get(ACCOUNTS + "?" + query).session(admin))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("BAD_REQUEST"));
        }
    }

    @Test
    void listRequiresAnActiveAdministrator() throws Exception {
        mvc.perform(get(ACCOUNTS)).andExpect(status().isUnauthorized());
        for (var role : List.of(Role.EMPLOYEE, Role.USER)) {
            mvc.perform(get(ACCOUNTS).session(session(create(role.name(), role))))
                    .andExpect(status().isForbidden());
        }
        var owner = create("owner", Role.ADMIN);
        var existingSession = session(owner);
        owner.deactivate();
        mvc.perform(get(ACCOUNTS).session(existingSession)).andExpect(status().isUnauthorized());
    }

    private User create(String username, Role role) {
        return users.save(new User(username, "test-password-hash", username, role));
    }

    private MockHttpSession session(User user) {
        var session = new MockHttpSession();
        session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return session;
    }
}
