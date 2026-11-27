package com.example.cafemanagementsystem.domains.users.controller;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads;
import com.example.cafemanagementsystem.domains.users.service.ManagerService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 직원 요청 처리
 * */
@RestController
@RequiredArgsConstructor
@RequestMapping("/app/manager")
public class ManagerController {

    private final ManagerService managerService;

    @PostMapping("/login")
    public void login(
            @RequestBody UserPayloads.UserLogin payload
    ) {
        this.managerService.loginManager(payload);
    }
}
