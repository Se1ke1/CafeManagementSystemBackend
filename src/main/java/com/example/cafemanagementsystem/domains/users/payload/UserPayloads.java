package com.example.cafemanagementsystem.domains.users.payload;

public class UserPayloads {
    public record UserLogin(
            String id,
            String password
    ) {}
}
