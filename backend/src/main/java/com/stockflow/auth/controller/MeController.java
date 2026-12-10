package com.stockflow.auth.controller;

import com.stockflow.auth.dto.ChangePasswordRequest;
import com.stockflow.auth.dto.TokenResponse;
import com.stockflow.auth.service.PasswordChangeService;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.AccessTokenService;
import com.stockflow.security.CookieFactory;
import com.stockflow.user.dto.UserView;
import com.stockflow.user.repository.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/me, POST /api/me/password (contracts/auth-api.md "Tài khoản của tôi"). */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final AppUserRepository users;
    private final PasswordChangeService passwordChangeService;
    private final AccessTokenService accessTokens;
    private final CookieFactory cookieFactory;

    public MeController(AppUserRepository users, PasswordChangeService passwordChangeService,
            AccessTokenService accessTokens, CookieFactory cookieFactory) {
        this.users = users;
        this.passwordChangeService = passwordChangeService;
        this.accessTokens = accessTokens;
        this.cookieFactory = cookieFactory;
    }

    @GetMapping
    public UserView me(@AuthenticationPrincipal Jwt jwt) {
        return users.findById(userId(jwt))
                .map(UserView::from)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHENTICATED));
    }

    @PostMapping("/password")
    public TokenResponse changePassword(@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request, HttpServletRequest http,
            HttpServletResponse response) {
        PasswordChangeService.ChangeResult result = passwordChangeService.change(userId(jwt),
                request.currentPassword(), request.newPassword(), http.getRemoteAddr(),
                http.getHeader(HttpHeaders.USER_AGENT));
        cookieFactory.setRefreshToken(response, result.refreshToken());
        return new TokenResponse(result.accessToken(), accessTokens.ttlSeconds(), UserView.from(result.user()));
    }

    private static Long userId(Jwt jwt) {
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException | NullPointerException e) {
            throw new ApiException(ErrorCode.UNAUTHENTICATED);
        }
    }
}
