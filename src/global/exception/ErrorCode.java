package com.example.cafemanagementsystem.global.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    INVALID_LOGIN(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 틀렸습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "카테고리를 찾을 수 없습니다."),
    MENU_NOT_FOUND(HttpStatus.NOT_FOUND, "메뉴를 찾을 수 없습니다."),
    MENU_SOLD_OUT(HttpStatus.CONFLICT, "품절된 메뉴입니다."),
    MENU_NOT_ORDERABLE(HttpStatus.CONFLICT, "주문할 수 없는 메뉴입니다."),
    INVALID_OPTION(HttpStatus.BAD_REQUEST, "잘못된 옵션 선택입니다."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."),
    INVALID_STATUS_CHANGE(HttpStatus.CONFLICT, "현재 상태에서 변경할 수 없는 상태입니다."),
    CANCEL_NOT_ALLOWED(HttpStatus.CONFLICT, "취소할 수 없는 주문입니다."),
    BACKUP_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "백업 중 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }
}