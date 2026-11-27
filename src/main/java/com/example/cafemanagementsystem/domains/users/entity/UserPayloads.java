package com.example.cafemanagementsystem.domains.users.payload;

import jakarta.validation.constraints.NotBlank;

public class UserPayloads {

    /** 로그인 요청 */
    public record UserLogin(
            @NotBlank(message = "아이디를 입력해 주세요.") String id,
            @NotBlank(message = "비밀번호를 입력해 주세요.") String password
    ) {}

    /** 로그인 성공 응답 */
    public record LoginResponse(
            String token,
            String id,
            String name,
            String role
    ) {}
}