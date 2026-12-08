package com.example.cafemanagementsystem.common.security;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.web.util.HttpSessionMutexListener;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class AccountSecurityConfiguration {

    @Bean
    ServletListenerRegistrationBean<HttpSessionMutexListener> sessionMutexListener() {
        return new ServletListenerRegistrationBean<>(new HttpSessionMutexListener());
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    RequestAttributeSecurityContextRepository requestSecurityContexts() {
        return new RequestAttributeSecurityContextRepository();
    }

    @Bean
    AccountSession accountSession(RequestAttributeSecurityContextRepository contexts) {
        return new AccountSession(contexts);
    }

    @Bean
    RequestRejectedHandler rejectedRequestHandler(ObjectMapper json) {
        return (request, response, ex) -> writeJson(json, response, HttpStatus.BAD_REQUEST,
                BaseResponse.failure("BAD_REQUEST", "Invalid HTTP request"));
    }

    @Bean
    SecurityFilterChain accountSecurity(HttpSecurity http, UserRepository users, ObjectMapper json,
                                        RequestAttributeSecurityContextRepository contexts, AccountSession accountSession,
                                        @Value("${cafe.kiosk.key:}") String kioskKey) throws Exception {
        var kiosk = kioskOrders(kioskKey);
        return http
                .securityContext(context -> context.securityContextRepository(contexts))
                .addFilterBefore(new AccountAuthenticationFilter(users, accountSession), AnonymousAuthenticationFilter.class)
                .anonymous(anonymous -> anonymous.principal(Account.guest()).authorities("ROLE_GUEST"))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) -> writeJson(json, response, HttpStatus.UNAUTHORIZED,
                                BaseResponse.failure("UNAUTHORIZED", "Authentication is required")))
                        .accessDeniedHandler((request, response, ex) -> {
                            var error = ex instanceof CsrfException
                                    ? BaseResponse.failure("CSRF_INVALID", "Missing or invalid CSRF token")
                                    : BaseResponse.failure("FORBIDDEN", "Access denied");
                            writeJson(json, response, HttpStatus.FORBIDDEN, error);
                        }))
                .logout(logout -> logout.logoutUrl("/app/logout").invalidateHttpSession(false)
                        .addLogoutHandler((request, response, authentication) -> accountSession.end(request))
                        .logoutSuccessHandler((request, response, authentication) ->
                                writeJson(json, response, HttpStatus.OK, BaseResponse.success(null))))
                .authorizeHttpRequests(access -> access
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/app/csrf", "/app/me",
                                "/app/menus/**", "/app/menu", "/app/menu/*", "/app/category").permitAll()
                        .requestMatchers(HttpMethod.POST, "/app/users/register", "/app/users/login",
                                "/app/manager/login", "/app/admin/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/app/category/new").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/app/orders/quote").hasAnyRole("GUEST", "USER")
                        .requestMatchers("/app/admin/**", "/app/menus/**").hasRole("ADMIN")
                        .requestMatchers("/app/manager/orders/**").hasAnyRole("EMPLOYEE", "ADMIN")
                        .requestMatchers("/app/users/cart/**", "/app/users/orders/**").hasRole("USER")
                        .requestMatchers(HttpMethod.POST, "/app/kiosk/orders", "/app/kiosk/orders/*/cancel").access(kiosk)
                        .requestMatchers(HttpMethod.GET, "/app/kiosk/orders/*", "/app/kiosk/orders/*/status",
                                "/app/kiosk/orders/*/receipt", "/app/kiosk/orders/*/stream").access(kiosk)
                        .anyRequest().denyAll())
                .build();
    }

    private static void writeJson(ObjectMapper json, HttpServletResponse response, HttpStatus status, BaseResponse<?> body)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8);
        json.writeValue(response.getOutputStream(), body);
    }

    private AuthorizationManager<RequestAuthorizationContext> kioskOrders(String key) {
        byte[] configured = key.isBlank() ? new byte[0] : key.getBytes(StandardCharsets.UTF_8);
        return AuthorizationManagers.allOf(
                AuthorityAuthorizationManager.hasAnyRole("GUEST", "USER"),
                (authentication, context) -> {
                    String supplied = context.getRequest().getHeader("X-Kiosk-Key");
                    return new AuthorizationDecision(configured.length > 0 && supplied != null
                            && MessageDigest.isEqual(configured, supplied.getBytes(StandardCharsets.UTF_8)));
                });
    }
}
