package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** T025: POST /api/auth/login (US1.1, US1.2, FR-005a, FR-008). */
class LoginApiTest extends IntegrationTestBase {

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    JwtDecoder jwtDecoder;

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(email, password)));
    }

    @Test
    void correctCredentialsReturnTokenResponseAndRefreshCookie() throws Exception {
        String email = uniqueEmail("ok");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");

        // email nhập hoa và có khoảng trắng vẫn khớp (FR-004)
        MvcResult result = login("  " + email.toUpperCase() + " ", DEFAULT_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.user.id").value(id))
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.role").value("STAFF"))
                .andExpect(jsonPath("$.user.status").value("ACTIVE"))
                .andExpect(jsonPath("$.user.mustChangePassword").value(false))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();

        String setCookie = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("refresh_token="))
                .findFirst().orElseThrow();
        assertThat(setCookie).contains("HttpOnly").contains("Path=/api/auth").contains("Max-Age=604800");

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        Jwt jwt = jwtDecoder.decode(body.get("accessToken").asText());
        assertThat(jwt.getSubject()).isEqualTo(String.valueOf(id));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("STAFF");
        assertThat(jwt.getClaimAsBoolean("pwd_change")).isFalse();
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));

        assertThat(jdbc.queryForObject("""
                select count(*) from security_event where type = 'LOGIN_SUCCESS' and target_user_id = ?
                """, Integer.class, id)).isEqualTo(1);
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveIdenticalAnswer() throws Exception {
        String email = uniqueEmail("wrong");
        createUser(email, DEFAULT_PASSWORD, "STAFF");

        String wrongPassword = login(email, "Sai123456")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = login(uniqueEmail("nobody"), "Sai123456")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(wrongPassword).get("message"))
                .isEqualTo(objectMapper.readTree(unknownEmail).get("message"));
    }

    @Test
    void lockedAccountWithCorrectPasswordIsRejected() throws Exception {
        String email = uniqueEmail("locked");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF", "LOCKED", false, null);

        login(email, DEFAULT_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));

        assertThat(jdbc.queryForObject("""
                select count(*) from security_event where type = 'LOGIN_REJECTED_LOCKED' and target_user_id = ?
                """, Integer.class, id)).isEqualTo(1);
    }

    @Test
    void lockedAccountWithWrongPasswordLooksLikeWrongPassword() throws Exception {
        String email = uniqueEmail("locked-wrong");
        createUser(email, DEFAULT_PASSWORD, "STAFF", "LOCKED", false, null);

        login(email, "Sai123456")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void expiredTemporaryPasswordIsRejectedOnlyAfterCorrectPassword() throws Exception {
        String email = uniqueEmail("expired");
        createUser(email, DEFAULT_PASSWORD, "STAFF", "ACTIVE", true, Instant.now().minus(Duration.ofHours(1)));

        login(email, "Sai123456")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login(email, DEFAULT_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TEMP_PASSWORD_EXPIRED"));
    }

    @Test
    void validTemporaryPasswordLogsInWithPasswordChangeFlag() throws Exception {
        String email = uniqueEmail("temp");
        createUser(email, DEFAULT_PASSWORD, "MANAGER", "ACTIVE", true, Instant.now().plus(Duration.ofDays(6)));

        MvcResult result = login(email, DEFAULT_PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(true))
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
        assertThat(jwtDecoder.decode(token).getClaimAsBoolean("pwd_change")).isTrue();
    }

    @Test
    void invalidBodyIsValidationFailed() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"khong-phai-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void veryLongPasswordIsInvalidCredentialsNotServerError() throws Exception {
        String email = uniqueEmail("long");
        createUser(email, DEFAULT_PASSWORD, "STAFF");

        login(email, "Ư".repeat(60) + "1")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }
}
