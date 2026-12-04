package com.example.cafemanagementsystem.domains.users.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.common.entity.Role;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Account;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.Registration;
import com.example.cafemanagementsystem.domains.users.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/app/users")
@RequiredArgsConstructor
public class UserController {
    private final AccountService accounts;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public BaseResponse<Account> register(@RequestBody Registration request) {
        var user = accounts.create(request.id(), request.password(), request.name(), Role.USER);
        return BaseResponse.success(Account.from(user));
    }
}
