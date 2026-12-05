package com.platform.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * 인증되지 않은 요청을 401 과 403 으로 가른다.
 *
 * 관리 화면은 401 을 받으면 로그인 화면으로 보낸다. 그래서 토큰이 없거나 끝난 요청만 401 이어야 한다.
 * 유효한 토큰인데도 인증이 안 된 경우(회사 사용자가 플랫폼 관리자 전용 경로를 부른 경우 등)는
 * 다시 로그인해도 풀리지 않는 권한 문제라 403 으로 둔다.
 * sendError 로 보내야 오류 본문 형식이 기존 403 응답과 같게 유지된다.
 */
public class TokenAwareAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;

    public TokenAwareAuthenticationEntryPoint(JwtProvider jwtProvider) {
        this.jwtProvider = jwtProvider;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.sendError(hasValidToken(request)
                ? HttpServletResponse.SC_FORBIDDEN
                : HttpServletResponse.SC_UNAUTHORIZED);
    }

    private boolean hasValidToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith(BEARER_PREFIX)
                ? header.substring(BEARER_PREFIX.length()).trim()
                : request.getParameter("access_token");
        return token != null && !token.isBlank() && jwtProvider.validateToken(token);
    }
}
