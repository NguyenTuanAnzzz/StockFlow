package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** T027: POST /api/auth/refresh (US1.3, US1.4, research R2). */
class RefreshApiTest extends IntegrationTestBase {

    /** Đăng nhập và trả về giá trị cookie refresh_token. */
    private String loginAndGetRefreshToken(String email) throws Exception {
        String setCookie = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("refresh_token="))
                .findFirst().orElseThrow();
        return setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
    }

    private ResultActions refresh(String token) throws Exception {
        var request = post("/api/auth/refresh").with(csrf());
        if (token != null) {
            request.cookie(new Cookie("refresh_token", token));
        }
        return mockMvc.perform(request);
    }

    private static String sha256(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        return HexFormat.of().formatHex(digest);
    }

    @Test
    void validCookieGivesNewAccessTokenWithCurrentRole() throws Exception {
        String email = uniqueEmail("refresh");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = loginAndGetRefreshToken(email);

        // vai trò đổi sau khi đăng nhập: lần refresh kế tiếp phải thấy vai trò mới (research R4)
        jdbc.update("update app_user set role = 'MANAGER' where id = ?", id);

        refresh(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.id").value(id))
                .andExpect(jsonPath("$.user.role").value("MANAGER"));
    }

    @Test
    void databaseStoresOnlySha256OfToken() throws Exception {
        String email = uniqueEmail("hash");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = loginAndGetRefreshToken(email);

        assertThat(token).hasSizeGreaterThanOrEqualTo(43);
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where token_hash = ?",
                Integer.class, token)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id = ? and token_hash = ?",
                Integer.class, id, sha256(token))).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select expires_at - created_at = interval '7 days' from refresh_token where user_id = ?
                """, Boolean.class, id)).isTrue();
    }

    @Test
    void missingUnknownOrExpiredTokenIsRejected() throws Exception {
        refresh(null).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
        refresh("khong-ton-tai")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_INVALID"));

        String email = uniqueEmail("expired");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = loginAndGetRefreshToken(email);
        jdbc.update("update refresh_token set expires_at = now() - interval '1 second' where user_id = ?", id);

        refresh(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    @Test
    void revokedTokenIsRejected() throws Exception {
        String email = uniqueEmail("revoked");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = loginAndGetRefreshToken(email);
        jdbc.update("delete from refresh_token where user_id = ?", id);

        refresh(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    @Test
    void lockedUserCannotRefresh() throws Exception {
        String email = uniqueEmail("locked");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = loginAndGetRefreshToken(email);
        jdbc.update("update app_user set status = 'LOCKED' where id = ?", id);

        refresh(token).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }
}
