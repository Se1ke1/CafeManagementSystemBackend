package com.example.cafemanagementsystem.domains.users.service;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.AccountPage;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class AccountService {
    private final UserRepository users;
    private final PasswordEncoder encoder;

    @Transactional(readOnly = true)
    public AccountPage listStaff(Role role, String cursor, int limit) {
        if (role != null && !role.isStaff()) {
            throw new BaseException(BaseExceptionStatus.STAFF_ROLE_REQUIRED);
        }
        if (limit < 1 || limit > 100) {
            throw new BaseException(BaseExceptionStatus.INVALID_STAFF_LIST);
        }
        UUID after = cursor == null ? null : BaseEntity.parseId(cursor)
                .orElseThrow(() -> new BaseException(BaseExceptionStatus.INVALID_STAFF_LIST));
        var roles = role == null ? List.of(Role.ADMIN, Role.EMPLOYEE) : List.of(role);
        var rows = users.findActiveStaff(roles, after, Limit.of(limit + 1));
        var items = rows.stream().limit(limit).map(Account::from).toList();
        String nextCursor = rows.size() > limit ? items.get(limit - 1).id() : null;
        return new AccountPage(items, nextCursor);
    }

    public User create(String username, String rawPassword, String name, Role role) {
        if (role == null || role == Role.GUEST) {
            throw new BaseException(BaseExceptionStatus.ACCOUNT_ROLE_REQUIRED);
        }
        String login = requiredText(username, User.USERNAME_LIMIT, BaseExceptionStatus.INVALID_USERNAME);
        String displayName = requiredText(name, User.NAME_LIMIT, BaseExceptionStatus.INVALID_DISPLAY_NAME);
        User user = new User(login, encodePassword(rawPassword), displayName, role);
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof ConstraintViolationException constraint
                    && constraint.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE) {
                throw new BaseException(BaseExceptionStatus.USERNAME_ALREADY_REGISTERED, ex);
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public User authenticate(String username, String rawPassword, Role expectedRole) {
        if (username == null || !validPassword(rawPassword)) {
            throw new BaseException(BaseExceptionStatus.INVALID_CREDENTIALS);
        }
        return users.findByActiveUsernameAndStateTrue(username.strip())
                .filter(user -> user.getRole() == expectedRole && user.matchesPassword(rawPassword, encoder))
                .orElseThrow(() -> new BaseException(BaseExceptionStatus.INVALID_CREDENTIALS));
    }

    public User updateStaff(String id, String name, String rawPassword) {
        User staff = lockStaff(id);
        if (name != null) {
            staff.rename(requiredText(name, User.NAME_LIMIT, BaseExceptionStatus.INVALID_DISPLAY_NAME));
        }
        if (rawPassword != null) {
            staff.changePasswordHash(encodePassword(rawPassword));
        }
        return staff;
    }

    public void deleteStaff(String id) {
        lockStaff(id).deactivate();
    }

    private User lockStaff(String id) {
        return BaseEntity.parseId(id).flatMap(users::lockActiveById)
                .filter(user -> user.getRole().isStaff())
                .orElseThrow(() -> new BaseException(BaseExceptionStatus.STAFF_ACCOUNT_NOT_FOUND));
    }

    private String requiredText(String input, int maxLength, BaseExceptionStatus invalidStatus) {
        String value = input == null ? "" : input.strip();
        if (value.isEmpty() || value.length() > maxLength) {
            throw new BaseException(invalidStatus);
        }
        return value;
    }

    private boolean validPassword(String rawPassword) {
        return rawPassword != null && !rawPassword.isBlank()
                && rawPassword.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private String encodePassword(String rawPassword) {
        if (!validPassword(rawPassword)) {
            throw new BaseException(BaseExceptionStatus.INVALID_PASSWORD);
        }
        return encoder.encode(rawPassword);
    }
}
