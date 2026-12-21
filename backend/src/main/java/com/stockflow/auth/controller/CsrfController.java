package com.stockflow.auth.controller;

import com.stockflow.auth.service.CsrfTokenService;
import com.stockflow.security.CookieFactory;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/auth/csrf: trả mã trong body và đặt cookie csrf_token (research R15). */
@RestController
@RequestMapping("/api/auth")
public class CsrfController {

    public record CsrfResponse(String csrfToken) {
        /** Spring in giá trị trả về ở log DEBUG; không để lọt mã CSRF (FR-033). */
        @Override
        public String toString() {
            return "CsrfResponse[csrfToken=***]";
        }
    }

    private final CsrfTokenService csrfTokenService;
    private final CookieFactory cookieFactory;

    public CsrfController(CsrfTokenService csrfTokenService, CookieFactory cookieFactory) {
        this.csrfTokenService = csrfTokenService;
        this.cookieFactory = cookieFactory;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(HttpServletResponse response) {
        String token = csrfTokenService.generate();
        cookieFactory.setCsrfToken(response, token);
        return new CsrfResponse(token);
    }
}
