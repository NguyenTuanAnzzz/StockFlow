package com.stockflow.auth.controller;

import com.stockflow.auth.dto.LoginRequest;
import com.stockflow.auth.dto.TokenResponse;
import com.stockflow.auth.service.LoginService;
import com.stockflow.auth.service.SessionRefreshService;
import com.stockflow.security.AccessTokenService;
import com.stockflow.security.CookieFactory;
import com.stockflow.user.dto.UserView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** POST /api/auth/login, POST /api/auth/refresh (contracts/auth-api.md). CSRF đã kiểm ở CsrfTokenFilter. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final LoginService loginService;
    private final SessionRefreshService sessionRefreshService;
    private final AccessTokenService accessTokens;
    private final CookieFactory cookieFactory;

    public AuthController(LoginService loginService, SessionRefreshService sessionRefreshService,
            AccessTokenService accessTokens, CookieFactory cookieFactory) {
        this.loginService = loginService;
        this.sessionRefreshService = sessionRefreshService;
        this.accessTokens = accessTokens;
        this.cookieFactory = cookieFactory;
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http,
            HttpServletResponse response) {
        LoginService.LoginResult result = loginService.login(request.email(), request.password(),
                http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT));
        cookieFactory.setRefreshToken(response, result.refreshToken());
        return new TokenResponse(result.accessToken(), accessTokens.ttlSeconds(), UserView.from(result.user()));
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(
            @CookieValue(name = CookieFactory.REFRESH_COOKIE, required = false) String refreshToken) {
        SessionRefreshService.RefreshResult result = sessionRefreshService.refresh(refreshToken);
        return new TokenResponse(result.accessToken(), accessTokens.ttlSeconds(), UserView.from(result.user()));
    }
}
