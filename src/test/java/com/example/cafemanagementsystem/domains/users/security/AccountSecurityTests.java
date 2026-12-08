package com.example.cafemanagementsystem.domains.users.security;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.common.security.AccountSecurityConfiguration;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AccountSecurityTests.ProbeController.class, properties = "cafe.kiosk.key=test-kiosk")
@Import({AccountSecurityConfiguration.class, AccountSecurityTests.ProbeController.class})
class AccountSecurityTests {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    UserRepository users;

    // These mappings stand in for domains that do not have application controllers yet.
    @TestComponent
    @RestController
    static class ProbeController {

        @GetMapping({"/app/users/cart", "/app/manager/orders/42", "/app/menus/42", "/app/uncatalogued"})
        String read() {
            return "ok";
        }

        @PostMapping({"/app/users/orders", "/app/kiosk/orders", "/app/kiosk/orders/42", "/app/menus"})
        String create() {
            return "ok";
        }

        @PatchMapping({"/app/manager/orders/42", "/app/menus/42"})
        String update() {
            return "ok";
        }
    }

    @ParameterizedTest
    @CsvSource({
            "GUEST,    401, 401, 401, 200, 401",
            "USER,     200, 200, 403, 200, 403",
            "EMPLOYEE, 403, 403, 200, 403, 403",
            "ADMIN,    403, 403, 200, 403, 200"
    })
    void enforcesCustomerStaffAndKioskBoundaries(Role role, int cart, int customerOrder,
                                                  int staffOrder, int kioskOrder, int menuWrite) throws Exception {
        MockHttpSession session = sessionFor(role);
        check(get("/app/users/cart"), session, cart);
        check(post("/app/users/orders").with(csrf()), session, customerOrder);
        check(get("/app/manager/orders/42"), session, staffOrder);
        check(patch("/app/manager/orders/42").with(csrf()), session, staffOrder);
        check(post("/app/kiosk/orders").with(csrf()).header("X-Kiosk-Key", "test-kiosk"), session, kioskOrder);
        check(get("/app/menus/42"), session, 200);
        check(post("/app/menus").with(csrf()), session, menuWrite);
        check(patch("/app/menus/42").with(csrf()), session, menuWrite);
    }

    @Test
    void refusesUnregisteredDevicesAndUnlistedRoutes() throws Exception {
        mvc.perform(post("/app/kiosk/orders").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post("/app/kiosk/orders").with(csrf()).header("X-Kiosk-Key", "incorrect"))
                .andExpect(status().isUnauthorized());
        check(post("/app/kiosk/orders").with(csrf()), sessionFor(Role.USER), 403);
        mvc.perform(post("/app/users/orders").with(csrf()).header("X-Kiosk-Key", "test-kiosk"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/app/kiosk/orders/42").with(csrf()).header("X-Kiosk-Key", "test-kiosk"))
                .andExpect(status().isUnauthorized());
        check(get("/app/uncatalogued"), sessionFor(Role.ADMIN), 403);
    }

    @Test
    void requiresCsrfForKioskCheckoutEvenOnARegisteredDevice() throws Exception {
        assertError(mvc.perform(post("/app/kiosk/orders").header("X-Kiosk-Key", "test-kiosk")), 403, "CSRF_INVALID");
        assertError(mvc.perform(post("/app/kiosk/orders").header("X-Kiosk-Key", "test-kiosk")
                .with(csrf().useInvalidToken())), 403, "CSRF_INVALID");
    }

    @Test
    void returnsJsonForAnonymousDeniedAndRejectedRequests() throws Exception {
        assertError(mvc.perform(get("/app/manager/orders/42")), 401, "UNAUTHORIZED");
        assertError(mvc.perform(get("/app/manager/orders/42").session(sessionFor(Role.USER))), 403, "FORBIDDEN");
        assertError(mvc.perform(request(HttpMethod.valueOf("PROPFIND"), "/app/me")), 400, "BAD_REQUEST");
    }

    private void assertError(ResultActions actions, int statusCode, String code) throws Exception {
        actions.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").hasJsonPath())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value(code))
                .andExpect(jsonPath("$.error.message").isNotEmpty());
    }

    @Test
    void refreshesAccessWhenAnActiveSessionLosesItsAccount() throws Exception {
        MockHttpSession session = sessionFor(Role.EMPLOYEE);
        check(get("/app/manager/orders/42"), session, 200);
        UUID accountId = UUID.fromString((String) session.getAttribute(AccountAuthenticationFilter.ACCOUNT_ID));
        when(users.findByIdAndStateTrue(accountId)).thenReturn(Optional.empty());
        check(get("/app/manager/orders/42"), session, 401);
    }

    private MockHttpSession sessionFor(Role role) {
        MockHttpSession session = new MockHttpSession();
        if (role != Role.GUEST) {
            User user = mock(User.class);
            UUID accountId = UUID.randomUUID();
            when(user.getId()).thenReturn(accountId);
            when(user.getRole()).thenReturn(role);
            when(users.findByIdAndStateTrue(accountId)).thenReturn(Optional.of(user));
            session.setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, accountId.toString());
        }
        return session;
    }

    private void check(MockHttpServletRequestBuilder request, MockHttpSession session, int expected) throws Exception {
        mvc.perform(request.session(session)).andExpect(status().is(expected));
    }
}
