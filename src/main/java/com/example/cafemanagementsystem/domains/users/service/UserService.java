package com.example.cafemanagementsystem.domains.users.service;

import com.example.cafemanagementsystem.domains.audit.service.AuditService;
import com.example.cafemanagementsystem.domains.users.entity.RevokedToken;
import com.example.cafemanagementsystem.domains.users.entity.User;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.LoginResponse;
import com.example.cafemanagementsystem.domains.users.payload.UserPayloads.UserLogin;
import com.example.cafemanagementsystem.domains.users.repository.RevokedTokenRepository;
import com.example.cafemanagementsystem.domains.users.repository.UserRepository;
import com.example.cafemanagementsystem.global.exception.BusinessException;
import com.example.cafemanagementsystem.global.exception.ErrorCode;
import com.example.cafemanagementsystem.global.jwt.JwtProvider;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final AuditService auditService;

    /** STF-01 직원 로그인 */
    @Transactional
    public LoginResponse login(UserLogin payload) {
        User user = userRepository.findById(payload.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_LOGIN));

        boolean passwordMatches = passwordEncoder.matches(payload.password(), user.getPassword());
        if (!user.isActive() || !passwordMatches) {
            throw new BusinessException(ErrorCode.INVALID_LOGIN);
        }

        String role = user.getRole().name();
        String token = jwtProvider.createToken(user.getId(), role);
        auditService.record(user.getId(), "LOGIN", "USER", user.getId(), "직원 로그인");
        return new LoginResponse(token, user.getId(), user.getName(), role);
    }

    /** STF-03 로그아웃: 토큰을 무효 목록에 넣습니다. */
    @Transactional
    public void logout(String token) {
        Claims claims = jwtProvider.parse(token);
        LocalDateTime expiresAt = LocalDateTime.ofInstant(
                claims.getExpiration().toInstant(), ZoneId.systemDefault());
        revokedTokenRepository.save(new RevokedToken(claims.getId(), expiresAt));
        auditService.record(claims.getSubject(), "LOGOUT", "USER", claims.getSubject(), "직원 로그아웃");
    }
}