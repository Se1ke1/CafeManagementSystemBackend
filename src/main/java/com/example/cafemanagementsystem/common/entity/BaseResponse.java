package com.example.cafemanagementsystem.common.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record BaseResponse<T>(boolean success, T data, ApiError error) {
    public record ApiError(String code, String message) {}

    public static <T> BaseResponse<T> success(T data) {
        return new BaseResponse<>(true, data, null);
    }

    public static <T> BaseResponse<T> failure(String code, String message) {
        return new BaseResponse<>(false, null, new ApiError(code, message));
    }

    public static <T> BaseResponse<T> failure(BaseExceptionStatus status) {
        return failure(status.getErrorCode(), status.getMessage());
    }

    public static <T> BaseResponse<T> failure(HttpStatusCode status) {
        return failure(status, null);
    }

    public static <T> BaseResponse<T> failure(HttpStatusCode status, String message) {
        HttpStatus known = HttpStatus.resolve(status.value());
        String code = known == null ? "HTTP_" + status.value() : known.name();
        String description = known == null ? "HTTP " + status.value() : known.getReasonPhrase();
        return failure(code, message == null ? description : message);
    }
}
