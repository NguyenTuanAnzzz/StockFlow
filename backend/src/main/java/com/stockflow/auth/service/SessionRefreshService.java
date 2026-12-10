package com.stockflow.auth.service;

import com.stockflow.auth.domain.RefreshToken;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.AccessTokenService;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Làm mới access token bằng refresh token trong cookie (US1.3, US1.4).
 * Đọc vai trò và trạng thái hiện tại từ database, nên đổi vai trò hay khóa có hiệu lực ở lần refresh kế tiếp.
 */
@Service
public class SessionRefreshService {

    private final RefreshTokenService refreshTokens;
    private final AppUserRepository users;
    private final AccessTokenService accessTokens;

    public SessionRefreshService(RefreshTokenService refreshTokens, AppUserRepository users,
            AccessTokenService accessTokens) {
        this.refreshTokens = refreshTokens;
        this.users = users;
        this.accessTokens = accessTokens;
    }

    public record RefreshResult(AppUser user, String accessToken) {
    }

    @Transactional(readOnly = true)
    public RefreshResult refresh(String refreshToken) {
        RefreshToken token = refreshTokens.findValid(refreshToken)
                .orElseThrow(() -> new ApiException(ErrorCode.REFRESH_INVALID));
        AppUser user = users.findById(token.getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.REFRESH_INVALID));
        if (user.isLocked()) {
            throw new ApiException(ErrorCode.ACCOUNT_LOCKED);
        }
        return new RefreshResult(user, accessTokens.issue(user));
    }
}
