package com.example.cafemanagementsystem.domains.users.payload;

import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

public final class UserPayloads {
    private UserPayloads() {}

    public record UserLogin(String id, String password) {}

    @JsonIgnoreProperties("role")
    public record Registration(String id, String password, String name) {}

    public record StaffRegistration(String id, String password, String name, Role role) {}

    public record StaffUpdate(String name, String password) {}

    public record AccountPage(List<Account> items, String nextCursor) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Account(String id, String username, String name, Role role) {
        public static Account from(User user) {
            return new Account(user.getId().toString(), user.getUsername(), user.getName(), user.getRole());
        }

        public static Account guest() {
            return new Account(null, null, null, Role.GUEST);
        }
    }
}
