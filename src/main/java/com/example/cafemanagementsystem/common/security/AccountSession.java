package com.example.cafemanagementsystem.common.security;

import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;

import java.util.List;

@RequiredArgsConstructor
public class AccountSession {
    private final RequestAttributeSecurityContextRepository contexts;

    public Account start(User user, HttpServletRequest request, HttpServletResponse response) {
        HttpSession previous = request.getSession(false);
        if (previous != null) {
            previous.invalidate();
        }
        request.getSession(true).setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return authenticateRequest(user, request, response);
    }

    Account authenticateRequest(User user, HttpServletRequest request, HttpServletResponse response) {
        Account account = Account.from(user);
        var authority = new SimpleGrantedAuthority("ROLE_" + account.role().name());
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(account, null, List.of(authority)));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        return account;
    }
}
