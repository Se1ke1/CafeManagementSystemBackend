package com.example.cafemanagementsystem.global.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

/** JWT 토큰 생성, 검증, 요청에서 토큰 꺼내기를 담당합니다. */
@Component
public class JwtProvider {

    private final SecretKey key;
    private final long expireMinutes;

    public JwtProvider(@Value("${jwt.secret}") String secret,
                       @Value("${jwt.expire-minutes}") long expireMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMinutes = expireMinutes;
    }

    public String createToken(String userId, String role) {
        Date now = new Date();
        Date expiration = new Date(now.getTime() + expireMinutes * 60_000L);
        return Jwts.builder()
                .id(UUID.randomUUID().toString())   // 토큰 고유 번호(jti). 로그아웃 시 이 값으로 무효화합니다.
                .subject(userId)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiration)
                .signWith(key)
                .compact();
    }

    /** 서명과 만료를 검사하고 내용(Claims)을 돌려줍니다. 잘못되면 예외가 납니다. */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 요청에서 토큰을 꺼냅니다.
     * 기본은 "Authorization: Bearer 토큰" 헤더입니다.
     * 브라우저의 EventSource(SSE)는 헤더를 못 보내서 ?token=... 쿼리로도 받습니다.
     */
    public String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        return request.getParameter("token");
    }
}