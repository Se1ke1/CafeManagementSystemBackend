package com.example.cafemanagementsystem.common.security;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public final class AccountAuthenticationFilter extends OncePerRequestFilter {

    public static final String ACCOUNT_ID = AccountAuthenticationFilter.class.getName() + ".accountId";

    private final UserRepository users;
    private final AccountSession accountSession;

    AccountAuthenticationFilter(UserRepository users, AccountSession accountSession) {
        this.users = users;
        this.accountSession = accountSession;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute(ACCOUNT_ID) instanceof String id) {
            BaseEntity.parseId(id).flatMap(users::findByIdAndStateTrue)
                    .filter(user -> user.getRole() != Role.GUEST)
                    .ifPresent(user -> accountSession.authenticateRequest(user, request, response));
        }
        chain.doFilter(request, response);
    }
}
