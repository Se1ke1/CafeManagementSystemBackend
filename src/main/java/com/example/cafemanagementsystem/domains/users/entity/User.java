package com.example.cafemanagementsystem.domains.users.entity;

import com.example.cafemanagementsystem.common.entity.BaseEntity;
import com.example.cafemanagementsystem.common.entity.Role;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.security.crypto.password.PasswordEncoder;

@Entity
@Table(name = "cafe_users",
        uniqueConstraints = @UniqueConstraint(name = "uk_cafe_users_active_username", columnNames = "active_username"),
        check = @CheckConstraint(name = "ck_cafe_users_role", constraint = "role in ('USER','EMPLOYEE','ADMIN')"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {
    public static final int USERNAME_LIMIT = 100;
    public static final int NAME_LIMIT = 100;

    @Getter
    @Column(nullable = false, length = USERNAME_LIMIT, updatable = false)
    private String username;

    @Column(name = "active_username", length = USERNAME_LIMIT)
    private String activeUsername;

    @Column(name = "password", nullable = false)
    private String passwordHash;

    @Getter
    @Column(nullable = false, length = NAME_LIMIT)
    private String name;

    @Getter
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16, updatable = false)
    private Role role;

    public User(String username, String passwordHash, String name, Role role) {
        this.username = username;
        this.activeUsername = username;
        this.passwordHash = passwordHash;
        this.name = name;
        this.role = role;
    }

    public boolean matchesPassword(String rawPassword, PasswordEncoder encoder) {
        return encoder.matches(rawPassword, passwordHash);
    }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void rename(String name) {
        this.name = name;
    }

    public void deactivate() {
        markInactive();
        activeUsername = null;
    }
}
