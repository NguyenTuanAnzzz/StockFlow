package com.stockflow.auth.controller;

import com.stockflow.auth.dto.LoginRequest;
import com.stockflow.auth.dto.TokenResponse;
import com.stockflow.auth.service.LoginService;
import com.stockflow.auth.service.LogoutService;
import com.stockflow.auth.service.SessionRefreshService;
import com.stockflow.security.AccessTokenService;
import com.stockflow.security.CookieFactory;
import com.stockflow.security.CurrentUser;
import com.stockflow.user.dto.UserView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** POST /api/auth/login, refresh, logout, logout-all (contracts/auth-api.md). CSRF đã kiểm ở CsrfTokenFilter. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final LoginService loginService;
    private final SessionRefreshService sessionRefreshService;
    private final AccessTokenService accessTokens;
    private final CookieFactory cookieFactory;
    private final LogoutService logoutService;

    public AuthController(LoginService loginService, SessionRefreshService sessionRefreshService,
            AccessTokenService accessTokens, CookieFactory cookieFactory, LogoutService logoutService) {
        this.loginService = loginService;
        this.sessionRefreshService = sessionRefreshService;
        this.accessTokens = accessTokens;
        this.cookieFactory = cookieFactory;
        this.logoutService = logoutService;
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

    /** Luôn 204, kể cả không có cookie: đăng xuất không được lộ phiên nào còn sống. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = CookieFactory.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        logoutService.logout(refreshToken);
        cookieFactory.clearRefreshToken(response);
    }

    /** Cần access token (Bearer): thu hồi mọi refresh token của người đang đăng nhập. */
    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http, HttpServletResponse response) {
        logoutService.logoutAll(CurrentUser.id(jwt), http.getRemoteAddr());
        cookieFactory.clearRefreshToken(response);
    }
}
