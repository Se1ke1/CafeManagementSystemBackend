package com.example.cafemanagementsystem.global.exception;

/** 업무 규칙 위반 시 던지는 예외. ErrorCode로 HTTP 상태와 메시지가 정해집니다. */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}