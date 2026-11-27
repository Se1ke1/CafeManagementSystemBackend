package com.example.cafemanagementsystem.domains.users.controller;

import com.example.cafemanagementsystem.domains.users.payload.UserPayloads;
import com.example.cafemanagementsystem.domains.users.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 일반 사용자 관련 요청 처리
 * */
@RestController
@RequestMapping("/app/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * 일반 사용자 로그인 요청
     * */
    @PostMapping("/login")
    public void login(
            @RequestBody UserPayloads.UserLogin payload
    ) {
        userService.loginNormalUser(payload);
    }
}
