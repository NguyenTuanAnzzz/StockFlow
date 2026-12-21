package com.stockflow.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Set;

/**
 * Các endpoint /api/auth/* xác thực bằng cookie, không bằng access token.
 * Logout-all không nằm đây vì nó cần Bearer.
 */
public final class PublicAuthEndpoints {

    public static final String[] POST_PATHS = {"/api/auth/login", "/api/auth/refresh", "/api/auth/logout"};
    public static final String CSRF_PATH = "/api/auth/csrf";

    private static final Set<String> POSTS = Set.of(POST_PATHS);

    private PublicAuthEndpoints() {
    }

    static boolean matches(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return switch (request.getMethod()) {
            case "GET" -> CSRF_PATH.equals(path);
            case "POST" -> POSTS.contains(path);
            default -> false;
        };
    }
}
