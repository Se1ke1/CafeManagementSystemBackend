package com.example.cafemanagementsystem.domains.users.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** 로그아웃된 토큰 목록. JWT는 서버에 저장되지 않으므로, 로그아웃한 토큰 번호(jti)를 여기 적어 막습니다. */
@Entity
@Table(name = "revoked_token")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RevokedToken {

    @Id
    @Column(length = 64)
    private String jti;

    private LocalDateTime expiresAt;

    public RevokedToken(String jti, LocalDateTime expiresAt) {
        this.jti = jti;
        this.expiresAt = expiresAt;
    }
}