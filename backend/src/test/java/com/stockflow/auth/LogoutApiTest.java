package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/** T059: POST /api/auth/logout, POST /api/auth/logout-all (US4, FR-017, research R3). */
class LogoutApiTest extends IntegrationTestBase {

    @Autowired
    ObjectMapper objectMapper;

    /** Một phiên đăng nhập thật: refresh token trong cookie và access token. */
    private record Session(String refreshToken, String accessToken) {
    }

    private Session login(String email) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse();
        String setCookie = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("refresh_token=")).findFirst().orElseThrow();
        String refresh = setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
        String access = objectMapper.readTree(response.getContentAsString()).get("accessToken").asText();
        return new Session(refresh, access);
    }

    private int refreshStatus(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").with(csrf())
                        .cookie(new Cookie("refresh_token", refreshToken)))
                .andReturn().getResponse().getStatus();
    }

    private int tokenCount(long userId) {
        return jdbc.queryForObject("select count(*) from refresh_token where user_id = ?", Integer.class, userId);
    }

    @Test
    void logoutRevokesOnlyThisDeviceAndExpiresCookie() throws Exception {
        String email = uniqueEmail("logout");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        Session phone = login(email);
        Session laptop = login(email);
        assertThat(tokenCount(id)).isEqualTo(2);

        String setCookie = mockMvc.perform(post("/api/auth/logout").with(csrf())
                        .cookie(new Cookie("refresh_token", phone.refreshToken())))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertThat(setCookie).startsWith("refresh_token=;").contains("Max-Age=0").contains("Path=/api/auth");
        assertThat(tokenCount(id)).isEqualTo(1);
        assertThat(refreshStatus(phone.refreshToken())).isEqualTo(401);
        assertThat(refreshStatus(laptop.refreshToken())).isEqualTo(200);
    }

    @Test
    void logoutWithoutOrWithUnknownCookieIsStillNoContent() throws Exception {
        mockMvc.perform(post("/api/auth/logout").with(csrf())).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/logout").with(csrf()).cookie(new Cookie("refresh_token", "khong-ton-tai")))
                .andExpect(status().isNoContent());
    }

    @Test
    void logoutNeedsCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void logoutAllRevokesEveryDeviceIncludingCurrentAndRecordsEvent() throws Exception {
        String email = uniqueEmail("logoutall");
        long id = createUser(email, DEFAULT_PASSWORD, "MANAGER");
        long other = createUser(uniqueEmail("bystander"), DEFAULT_PASSWORD, "STAFF");
        Session first = login(email);
        Session second = login(email);
        login(uniqueEmailOf(other));

        String setCookie = mockMvc.perform(post("/api/auth/logout-all").with(csrf())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + first.accessToken())
                        .cookie(new Cookie("refresh_token", first.refreshToken())))
                .andExpect(status().isNoContent())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertThat(setCookie).startsWith("refresh_token=;").contains("Max-Age=0");
        assertThat(tokenCount(id)).isZero();
        assertThat(tokenCount(other)).isEqualTo(1);
        assertThat(refreshStatus(first.refreshToken())).isEqualTo(401);
        assertThat(refreshStatus(second.refreshToken())).isEqualTo(401);
        assertThat(jdbc.queryForObject("""
                select count(*) from security_event
                where type = 'LOGOUT_ALL' and actor_id = ? and target_user_id = ? and target_email = ?
                """, Integer.class, id, id, email)).isEqualTo(1);
    }

    @Test
    void logoutAllNeedsLoginAndCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/logout-all").with(csrf()))
                .andExpect(status().isUnauthorized());

        String email = uniqueEmail("logoutall-csrf");
        createUser(email, DEFAULT_PASSWORD, "STAFF");
        Session session = login(email);
        mockMvc.perform(post("/api/auth/logout-all")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + session.accessToken()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    private String uniqueEmailOf(long userId) {
        return jdbc.queryForObject("select email from app_user where id = ?", String.class, userId);
    }
}
