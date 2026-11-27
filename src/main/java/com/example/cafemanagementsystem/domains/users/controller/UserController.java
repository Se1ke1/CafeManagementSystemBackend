package com.example.cafemanagementsystem.domains.users.controller;

import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.LoginResponse;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.UserLogin;
import com.example.cafemanagementsystem.domains.users.service.UserService;
import com.example.cafemanagementsystem.global.jwt.JwtProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** 직원 인증 API (STF-01, STF-03) */
@RestController
@RequestMapping("/api/staff")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final JwtProvider jwtProvider;

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody UserLogin payload) {
        return userService.login(payload);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        userService.logout(jwtProvider.resolveToken(request));
        return ResponseEntity.noContent().build();
    }
}