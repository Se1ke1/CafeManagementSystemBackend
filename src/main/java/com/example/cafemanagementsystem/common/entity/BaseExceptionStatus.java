package com.example.cafemanagementsystem.common.entity;

import lombok.Getter;

/**
 * 도메인 예외의 HTTP 상태와 클라이언트에 공개할 코드 및 메시지.
 * */
@Getter
public enum BaseExceptionStatus {
    CATEGORY_NOT_FOUND(400, "해당 카테고리가 존재하지 않습니다."),
    ACCOUNT_ROLE_REQUIRED(400, "BAD_REQUEST", "An account role is required"),
    STAFF_ROLE_REQUIRED(400, "BAD_REQUEST", "직원 또는 관리자 역할을 선택하세요."),
    INVALID_USERNAME(400, "BAD_REQUEST", "username must have between 1 and 100 characters"),
    INVALID_DISPLAY_NAME(400, "BAD_REQUEST", "name must have between 1 and 100 characters"),
    INVALID_PASSWORD(400, "BAD_REQUEST", "Password must be nonblank and at most 72 UTF-8 bytes"),
    INVALID_CREDENTIALS(401, "UNAUTHORIZED", "Invalid credentials"),
    STAFF_ACCOUNT_NOT_FOUND(404, "NOT_FOUND", "Staff account not found"),
    USERNAME_ALREADY_REGISTERED(409, "CONFLICT", "Username is already registered"),
    SERVER_NOT_AVAILABLE(500, "서버 내부 오류가 발생했습니다.");

    private final int code;
    private final String errorCode;
    private final String message;

    BaseExceptionStatus(int code, String message) {
        this(code, null, message);
    }

    BaseExceptionStatus(int code, String errorCode, String message) {
        this.code = code;
        this.errorCode = errorCode == null ? name() : errorCode;
        this.message = message;
    }
}
