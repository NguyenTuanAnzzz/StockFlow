package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** T038: POST /api/me/password (US3, FR-013, FR-014, FR-005a). */
class ChangePasswordApiTest extends IntegrationTestBase {

    private static final String NEW_PASSWORD = "MoiHon2026";

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JwtDecoder jwtDecoder;

    /** Đăng nhập thật, trả về access token. */
    private String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("accessToken").asText();
    }

    private ResultActions change(String accessToken, String current, String next) throws Exception {
        return mockMvc.perform(post("/api/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        java.util.Map.of("currentPassword", current, "newPassword", next))));
    }

    private int refreshTokens(long userId) {
        return jdbc.queryForObject("select count(*) from refresh_token where user_id = ?", Integer.class, userId);
    }

    @Test
    void successIssuesNewSessionRevokesOldOnesAndLogsEvent() throws Exception {
        String email = uniqueEmail("change");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF", "ACTIVE", true, Instant.now().plus(Duration.ofDays(3)));
        String token = login(email, DEFAULT_PASSWORD);
        login(email, DEFAULT_PASSWORD); // phiên thứ hai, ví dụ máy khác
        assertThat(refreshTokens(id)).isEqualTo(2);

        MvcResult result = change(token, DEFAULT_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(jwtDecoder.decode(body.get("accessToken").asText()).getClaimAsBoolean("pwd_change")).isFalse();
        assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
                .anyMatch(c -> c.startsWith("refresh_token=") && c.contains("Path=/api/auth"));

        // Hai phiên cũ bị xóa, chỉ còn phiên mới vừa cấp
        assertThat(refreshTokens(id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select must_change_password = false and temp_password_expires_at is null from app_user where id = ?
                """, Boolean.class, id)).isTrue();
        assertThat(passwordEncoder.matches(NEW_PASSWORD,
                jdbc.queryForObject("select password_hash from app_user where id = ?", String.class, id))).isTrue();
        assertThat(jdbc.queryForObject("""
                select count(*) from security_event where type = 'PASSWORD_CHANGED' and target_user_id = ? and actor_id = ?
                """, Integer.class, id, id)).isEqualTo(1);

        // Mật khẩu cũ không còn đăng nhập được, mật khẩu mới thì được
        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isUnauthorized());
        login(email, NEW_PASSWORD);
    }

    @Test
    void wrongCurrentPasswordIsRejected() throws Exception {
        String email = uniqueEmail("wrong-current");
        createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = login(email, DEFAULT_PASSWORD);

        change(token, "Sai123456", NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_WRONG"));
    }

    @Test
    void reusedPasswordIsRejected() throws Exception {
        String email = uniqueEmail("reuse");
        createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = login(email, DEFAULT_PASSWORD);

        change(token, DEFAULT_PASSWORD, DEFAULT_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_REUSED"));
    }

    @Test
    void weakOrTooLongPasswordIsRejected() throws Exception {
        String email = uniqueEmail("weak");
        createUser(email, DEFAULT_PASSWORD, "STAFF");
        String token = login(email, DEFAULT_PASSWORD);

        for (String weak : new String[] {"ngan1", "chicochu", "12345678", "a1".repeat(33)}) {
            change(token, DEFAULT_PASSWORD, weak)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
        }
    }

    @Test
    void expiredTemporaryPasswordCannotBeChanged() throws Exception {
        String email = uniqueEmail("expired");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF", "ACTIVE", true,
                Instant.now().plus(Duration.ofDays(1)));
        String token = login(email, DEFAULT_PASSWORD);
        // mật khẩu tạm hết hạn trong lúc access token vẫn còn hiệu lực
        jdbc.update("update app_user set temp_password_expires_at = now() - interval '1 second' where id = ?", id);

        change(token, DEFAULT_PASSWORD, NEW_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TEMP_PASSWORD_EXPIRED"));
    }

    @Test
    void meReturnsCurrentUser() throws Exception {
        String email = uniqueEmail("me");
        long id = createUser(email, DEFAULT_PASSWORD, "MANAGER");
        String token = login(email, DEFAULT_PASSWORD);

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("MANAGER"));
    }
}
