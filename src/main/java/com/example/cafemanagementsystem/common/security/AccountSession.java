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
import org.springframework.web.util.WebUtils;

import java.util.List;

@RequiredArgsConstructor
public class AccountSession {
    private final RequestAttributeSecurityContextRepository contexts;

    public Account start(User user, HttpServletRequest request, HttpServletResponse response) {
        end(request);
        request.getSession(true).setAttribute(AccountAuthenticationFilter.ACCOUNT_ID, user.getId().toString());
        return authenticateRequest(user, request, response);
    }

    public void end(HttpServletRequest request) {
        HttpSession previous = request.getSession(false);
        if (previous == null) return;
        try {
            // Hand off the terminal only after any payment already holding this visit's mutex commits.
            synchronized (WebUtils.getSessionMutex(previous)) {
                previous.invalidate();
            }
        } catch (IllegalStateException alreadyEnded) {
            // A simultaneous logout can already have invalidated this same session.
        }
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
