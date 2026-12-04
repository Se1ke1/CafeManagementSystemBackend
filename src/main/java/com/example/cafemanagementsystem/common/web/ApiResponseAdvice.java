package com.example.cafemanagementsystem.common.web;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import tools.jackson.databind.ObjectMapper;

@RestControllerAdvice
public class ApiResponseAdvice implements ResponseBodyAdvice<Object> {
    private final ObjectMapper mapper;

    public ApiResponseAdvice(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return JacksonJsonHttpMessageConverter.class.isAssignableFrom(converterType)
                || StringHttpMessageConverter.class.isAssignableFrom(converterType);
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType contentType,
                                  Class<? extends HttpMessageConverter<?>> converterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        int status = ((ServletServerHttpResponse) response).getServletResponse().getStatus();
        if (request.getMethod() == HttpMethod.HEAD || status < 200 || status == 204 || status == 205 || status == 304) {
            return null;
        }
        HttpStatusCode statusCode = HttpStatusCode.valueOf(status);
        if (body instanceof BaseResponse<?> || statusCode.is3xxRedirection()) {
            return body;
        }
        BaseResponse<?> envelope = statusCode.isError() ? BaseResponse.failure(statusCode) : BaseResponse.success(body);
        response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
        if (StringHttpMessageConverter.class.isAssignableFrom(converterType)) {
            // MVC chooses the String converter before advice and it can only write a String.
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            return mapper.writeValueAsString(envelope);
        }
        return envelope;
    }
}
