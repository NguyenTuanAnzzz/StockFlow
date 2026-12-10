package com.stockflow.security;

import com.stockflow.common.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * FR-011, research R5: access token có claim pwd_change=true chỉ gọi được
 * GET /api/me, POST /api/me/password, POST /api/auth/logout (và các endpoint công khai dùng cookie của /api/auth).
 * Còn lại trả 403 PASSWORD_CHANGE_REQUIRED.
 */
public class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    private final JsonErrorWriter writer;

    public PasswordChangeRequiredFilter(JsonErrorWriter writer) {
        this.writer = writer;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (mustChangePassword() && !isAllowed(request)) {
            writer.write(request, response, ErrorCode.PASSWORD_CHANGE_REQUIRED);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean mustChangePassword() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth instanceof JwtAuthenticationToken jwt
                && Boolean.TRUE.equals(jwt.getToken().getClaimAsBoolean(AccessTokenService.CLAIM_PASSWORD_CHANGE));
    }

    private static boolean isAllowed(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String method = request.getMethod();
        if ("GET".equals(method) && "/api/me".equals(path)) {
            return true;
        }
        if ("POST".equals(method) && "/api/me/password".equals(path)) {
            return true;
        }
        return PublicAuthEndpoints.matches(request);
    }
}
