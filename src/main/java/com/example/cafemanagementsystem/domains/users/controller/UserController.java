package com.example.cafemanagementsystem.domains.users.controller;

import org.apache.catalina.User;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 직원 관련 요청 처리
 * */
@RestController
@RequestMapping("/app/users")
public class UserController {

    /**
     * 직원 로그인 요청
     * */
    @PostMapping("/login")
    public void login(@RequestBody User user){

    }
}
