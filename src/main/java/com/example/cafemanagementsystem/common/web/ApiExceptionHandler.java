package com.example.cafemanagementsystem.common.web;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import com.example.cafemanagementsystem.common.entity.BaseResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<BaseResponse<Void>> malformedMultipart(MultipartException ex) {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(BaseResponse.failure(HttpStatus.BAD_REQUEST, "파일 전송 형식을 확인해 주세요."));
    }

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<BaseResponse<Void>> handleBaseException(BaseException ex) {
        BaseExceptionStatus status = ex.getStatus();
        if (status.getCode() >= 500) {
            logger.error("Application error: " + status.name(), ex);
        }
        return ResponseEntity.status(status.getCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(BaseResponse.failure(status));
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        BaseResponse<?> failure = ex instanceof MaxUploadSizeExceededException
                ? BaseResponse.failure(BaseExceptionStatus.CATALOG_IMAGE_TOO_LARGE) : BaseResponse.failure(status);
        // Framework subclasses may include paths or rejected input in their reason.
        if (status.is4xxClientError() && ex.getClass() == ResponseStatusException.class) {
            String reason = ((ResponseStatusException) ex).getReason();
            if (reason != null && !reason.isBlank()) {
                failure = BaseResponse.failure(status, reason);
            }
        }
        if (status.is5xxServerError()) {
            logger.error("MVC request failed with HTTP " + status.value() + " (" + ex.getClass().getName() + ")");
        }
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(ex, failure, responseHeaders, status, request);
    }

    @ExceptionHandler(Exception.class)
    public @Nullable ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) throws Exception {
        // The security filter chain resolves authorization failures, including nested method-security exceptions.
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof AccessDeniedException || cause instanceof AuthenticationException) {
                throw ex;
            }
        }
        return handleExceptionInternal(ex, null, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
    }
}
