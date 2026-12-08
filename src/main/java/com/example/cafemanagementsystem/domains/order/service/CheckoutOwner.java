package com.example.cafemanagementsystem.domains.order.service;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.common.security.AccountAuthenticationFilter;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.util.WebUtils;

import java.util.UUID;

/** A guest's random order owner stays on the server for the lifetime of one kiosk visit. */
public record CheckoutOwner(UUID memberId, UUID kioskSessionId) {
    public static final String EXPECTED_MEMBER_HEADER = "X-Expected-Member-Id";
    private static final String GUEST_OWNER = CheckoutOwner.class.getName();

    public CheckoutOwner {
        if ((memberId == null) == (kioskSessionId == null)) {
            throw new IllegalArgumentException("A checkout requires exactly one owner");
        }
    }

    public static CheckoutOwner from(Account account, HttpSession session) {
        return from(account, session, null);
    }

    public static CheckoutOwner from(Account account, HttpSession session, String expectedMemberId) {
        synchronized (sessionMutex(session)) {
            try {
                if (expectedMemberId != null && (account.role() != Role.USER || !expectedMemberId.equals(account.id()))) {
                    throw new BaseException(BaseExceptionStatus.CHECKOUT_SESSION_ENDED);
                }
                if (account.role() == Role.USER) {
                    if (!account.id().equals(session.getAttribute(AccountAuthenticationFilter.ACCOUNT_ID))) {
                        throw new BaseException(BaseExceptionStatus.CHECKOUT_SESSION_ENDED);
                    }
                    return new CheckoutOwner(UUID.fromString(account.id()), null);
                }
                if (account.role() != Role.GUEST) throw new IllegalArgumentException("Invalid checkout role");
                var id = (UUID) session.getAttribute(GUEST_OWNER);
                if (id == null) {
                    id = UUID.randomUUID();
                    session.setAttribute(GUEST_OWNER, id);
                }
                return new CheckoutOwner(null, id);
            } catch (IllegalStateException expired) {
                throw new BaseException(BaseExceptionStatus.CHECKOUT_SESSION_ENDED);
            }
        }
    }

    public static Object sessionMutex(HttpSession session) {
        try {
            return WebUtils.getSessionMutex(session);
        } catch (IllegalStateException expired) {
            throw new BaseException(BaseExceptionStatus.CHECKOUT_SESSION_ENDED);
        }
    }

    static boolean isCurrentGuest(UUID id, HttpSession session) {
        return id.equals(session.getAttribute(GUEST_OWNER));
    }
}
