package com.example.cafemanagementsystem.domains.users.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.UserLogin;
import com.example.cafemanagementsystem.common.security.AccountSession;
import com.example.cafemanagementsystem.domains.users.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/app")
@RequiredArgsConstructor
public class SessionController {
    private final AccountService accounts;
    private final AccountSession accountSession;

    @GetMapping("/csrf")
    public BaseResponse<CsrfToken> csrf(CsrfToken token) {
        return BaseResponse.success(token);
    }

    @GetMapping("/me")
    public BaseResponse<Account> currentAccount(@AuthenticationPrincipal Account account) {
        return BaseResponse.success(account == null ? Account.guest() : account);
    }

    @PostMapping("/users/login")
    public BaseResponse<Account> loginCustomer(@RequestBody UserLogin credentials,
                                              HttpServletRequest request, HttpServletResponse response) {
        return login(credentials, Role.USER, request, response);
    }

    @PostMapping("/manager/login")
    public BaseResponse<Account> loginEmployee(@RequestBody UserLogin credentials,
                                              HttpServletRequest request, HttpServletResponse response) {
        return login(credentials, Role.EMPLOYEE, request, response);
    }

    @PostMapping("/admin/login")
    public BaseResponse<Account> loginAdmin(@RequestBody UserLogin credentials,
                                           HttpServletRequest request, HttpServletResponse response) {
        return login(credentials, Role.ADMIN, request, response);
    }

    private BaseResponse<Account> login(UserLogin credentials, Role role, HttpServletRequest request, HttpServletResponse response) {
        User account = accounts.authenticate(credentials.id(), credentials.password(), role);
        return BaseResponse.success(accountSession.start(account, request, response));
    }
}
