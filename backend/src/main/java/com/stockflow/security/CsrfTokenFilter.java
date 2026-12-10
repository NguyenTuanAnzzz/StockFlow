package com.stockflow.security;

import com.stockflow.common.error.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Chống CSRF kiểu double-submit (FR-032, research R15): mọi POST tới /api/auth/* phải gửi header
 * X-CSRF-Token trùng với cookie csrf_token. Thiếu hoặc khác thì 403 CSRF_INVALID.
 * Không đăng ký làm bean để Spring Boot không gắn nó thêm một lần vào servlet container.
 */
public class CsrfTokenFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-CSRF-Token";

    private final JsonErrorWriter writer;

    public CsrfTokenFilter(JsonErrorWriter writer) {
        this.writer = writer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !"POST".equalsIgnoreCase(request.getMethod()) || !path.startsWith(CookieFactory.AUTH_PATH + "/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        String cookie = cookieValue(request);

        if (header == null || header.isEmpty() || cookie == null || !constantTimeEquals(header, cookie)) {
            writer.write(request, response, ErrorCode.CSRF_INVALID);
            return;
        }
        chain.doFilter(request, response);
    }

    private static String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (CookieFactory.CSRF_COOKIE.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
