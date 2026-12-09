package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.order.service.OrderStreams;
import com.example.cafemanagementsystem.domains.users.controller.AdminController;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.StaffRegistration;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.StaffUpdate;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc
class AccountHttpTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    @Autowired AdminController adminController;
    @Autowired OrderStreams orderStreams;

    @Test
    void anonymousVisitorHasGuestRoleWithoutCreatingAnAccount() throws Exception {
        Long before = jdbc.queryForObject("select count(*) from `user`", Long.class);
        mvc.perform(get("/app/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.role").value("GUEST"));
        assertThat(jdbc.queryForObject("select count(*) from `user`", Long.class)).isEqualTo(before);
    }

    @Test
    void publicRegistrationAndLoginGrantOnlyCustomerAccess() throws Exception {
        var guest = new MockHttpSession();
        String account = """
                {"id":"web-customer","name":"단골","password":"sample-password","role":"ADMIN"}
                """;
        submit(guest, post("/app/users/register").content(account))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
        String login = """
                {"id":"web-customer","password":"sample-password"}
                """;
        submit(guest, post("/app/admin/login").content(login)).andExpect(status().isUnauthorized());
        submit(guest, post("/app/users/login").content("""
                {"id":"web-customer","password":"wrong"}
                """)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        String previousId = guest.getId();
        MockHttpSession member = (MockHttpSession) submit(guest, post("/app/users/login").content(login))
                .andExpect(status().isOk()).andExpect(authenticatedAs(Role.USER))
                .andReturn().getRequest().getSession(false);
        assertThat(member).isNotNull();
        assertThat(member.getId()).isNotEqualTo(previousId);
        mvc.perform(get("/app/me").session(member)).andExpect(jsonPath("$.data.role").value("USER"));
        submit(member, post("/app/admin/accounts").content(account)).andExpect(status().isForbidden());
        submit(member, post("/app/logout")).andExpect(status().isOk())
                .andExpect(content().json("""
                        {"success":true,"data":null,"error":null}
                        """));
        assertThat(member.isInvalid()).isTrue();
        mvc.perform(get("/app/me")).andExpect(jsonPath("$.data.role").value("GUEST"));
    }

    @Test
    @WithAnonymousUser
    void adminControllerRejectsGuestInvocations() {
        assertStaffWritesDenied("guest");
    }

    @Test
    @WithMockUser(roles = "USER")
    void adminControllerRejectsCustomerInvocations() {
        assertStaffWritesDenied("customer");
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void adminControllerRejectsEmployeeInvocations() {
        assertStaffWritesDenied("employee");
    }

    private void assertStaffWritesDenied(String caller) {
        String username = "forbidden-" + caller;
        var registration = new StaffRegistration(username, "sample-password", "직원", Role.EMPLOYEE);
        assertThatThrownBy(() -> adminController.register(registration)).isInstanceOf(AccessDeniedException.class);
        assertThat(jdbc.queryForObject("select count(*) from `user` where username = ?", Long.class, username))
                .isZero();
        // A protected method must refuse the caller before it looks up the target account.
        assertThatThrownBy(() -> adminController.update("missing", new StaffUpdate("수정", null)))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> adminController.delete("missing")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void categoryReadsArePublicAndOnlyAdminWritesReachCategoryValidation() throws Exception {
        mvc.perform(get("/app/category"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        String category = """
                {"categoryName":"음료","upperCategory":"00000000-0000-0000-0000-000000000000"}
                """;
        insertAccount("category-owner", "secret", Role.ADMIN);
        MockHttpSession admin = login("/app/admin/login", "category-owner", "secret", Role.ADMIN);
        submit(admin, post("/app/category/new").content(category))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"success":false,"data":null,"error":{
                            "code":"CATEGORY_NOT_FOUND","message":"해당 카테고리가 존재하지 않습니다."}}
                        """, JsonCompareMode.STRICT));

        insertAccount("category-member", "secret", Role.USER);
        MockHttpSession member = login("/app/users/login", "category-member", "secret", Role.USER);
        submit(member, post("/app/category/new").content(category))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void adminCanManageBothStaffRolesAndDeletionRevokesAnExistingLogin() throws Exception {
        insertAccount("owner", "secret", Role.ADMIN);
        MockHttpSession admin = login("/app/admin/login", "owner", "secret", Role.ADMIN);

        for (String role : new String[]{"EMPLOYEE", "ADMIN"}) {
            String username = "hired-" + role;
            String creation = """
                    {"id":"%s","name":"입사자","password":"initial","role":"%s"}
                    """.formatted(username, role);
            String body = submit(admin, post("/app/admin/accounts").content(creation))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.role").value(role))
                    .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(body, "$.data.id");
            submit(admin, patch("/app/admin/accounts/{id}", id).content("""
                    {"name":"수정된 이름","password":"updated"}
                    """)).andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("수정된 이름"));
            String loginPath = role.equals("EMPLOYEE") ? "/app/manager/login" : "/app/admin/login";
            MockHttpSession staff = login(loginPath, username, "updated", Role.valueOf(role));
            mvc.perform(get("/app/me").session(staff)).andExpect(jsonPath("$.data.role").value(role));
            String board = "/app/manager/orders";
            mvc.perform(get(board).session(staff)).andExpect(status().isOk());
            var openStream = mvc.perform(get(board + "/stream").session(staff))
                    .andExpect(request().asyncStarted()).andReturn();
            if (role.equals("EMPLOYEE")) {
                submit(staff, delete("/app/admin/accounts/{id}", id)).andExpect(status().isForbidden());
            }
            submit(admin, delete("/app/admin/accounts/{id}", id)).andExpect(status().isOk())
                    .andExpect(content().json("""
                            {"success":true,"data":null,"error":null}
                            """));
            mvc.perform(get("/app/me").session(staff)).andExpect(jsonPath("$.data.role").value("GUEST"));
            mvc.perform(get(board).session(staff)).andExpect(status().isUnauthorized());
            mvc.perform(get(board + "/stream").session(staff)).andExpect(status().isUnauthorized());
            orderStreams.heartbeat();
            assertThat(openStream.getAsyncResult(1000)).as("revoked live subscription completed").isNull();
        }
    }

    private void insertAccount(String username, String password, Role role) {
        jdbc.update("""
                insert into `user`
                  (id, username, active_username, password, name, role, state, created_at, updated_at)
                values (random_uuid(), ?, ?, ?, ?, ?, true, current_timestamp, current_timestamp)
                """, username, username, encoder.encode(password), username, role.name());
    }

    private MockHttpSession login(String path, String id, String password, Role expectedRole) throws Exception {
        String body = """
                {"id":"%s","password":"%s"}
                """.formatted(id, password);
        return (MockHttpSession) submit(new MockHttpSession(), post(path).content(body))
                .andExpect(status().isOk()).andExpect(authenticatedAs(expectedRole))
                .andReturn().getRequest().getSession(false);
    }

    private ResultMatcher authenticatedAs(Role role) {
        return result -> {
            var contexts = new RequestAttributeSecurityContextRepository();
            var authentication = contexts.loadDeferredContext(result.getRequest()).get().getAuthentication();
            assertThat(authentication).as("authentication on the login request").isNotNull();
            assertThat(authentication.isAuthenticated()).isTrue();
            assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                    .containsExactly("ROLE_" + role.name());
        };
    }

    private ResultActions submit(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        String response = mvc.perform(get("/app/csrf").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String header = JsonPath.read(response, "$.data.headerName");
        String token = JsonPath.read(response, "$.data.token");
        return mvc.perform(request.session(session).contentType(MediaType.APPLICATION_JSON).header(header, token));
    }
}
