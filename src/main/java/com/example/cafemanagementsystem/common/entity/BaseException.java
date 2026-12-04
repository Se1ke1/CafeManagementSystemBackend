package com.example.cafemanagementsystem.common.entity;

import lombok.Getter;

@Getter
public class BaseException extends RuntimeException {
    private final BaseExceptionStatus status;

    public BaseException(BaseExceptionStatus status) {
        this(status, null);
    }

    public BaseException(BaseExceptionStatus status, Throwable cause) {
        super(status.getMessage(), cause);
        this.status = status;
    }
}
