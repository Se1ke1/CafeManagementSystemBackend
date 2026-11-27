package com.example.cafemanagementsystem.global.jwt;

import com.example.cafemanagementsystem.domains.users.repository.RevokedTokenRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 요청마다 토큰을 검사해서 "누구인지(로그인 정보)"를 Spring Security에 알려 줍니다.
 * 토큰이 없거나 잘못되면 그냥 통과시키고, 보호된 주소라면 나중에 401이 나갑니다.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtProvider jwtProvider;
    private final RevokedTokenRepository revokedTokenRepository;

    public JwtAuthenticationFilter(JwtProvider jwtProvider, RevokedTokenRepository revokedTokenRepository) {
        this.jwtProvider = jwtProvider;
        this.revokedTokenRepository = revokedTokenRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String token = jwtProvider.resolveToken(request);
        if (token != null) {
            try {
                Claims claims = jwtProvider.parse(token);
                if (!revokedTokenRepository.existsById(claims.getId())) {
                    String role = claims.get("role", String.class);
                    var authentication = new UsernamePasswordAuthenticationToken(
                            claims.getSubject(),
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException e) {
                // 잘못된 토큰은 무시합니다. 인증 정보가 없으므로 보호된 API에서 401이 됩니다.
            }
        }
        chain.doFilter(request, response);
    }
}