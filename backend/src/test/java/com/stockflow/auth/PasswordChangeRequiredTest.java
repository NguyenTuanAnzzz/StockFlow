package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/** T037: tài khoản "phải đổi mật khẩu" chỉ gọi được 3 endpoint (FR-011, research R5). */
class PasswordChangeRequiredTest extends IntegrationTestBase {

    private static JwtRequestPostProcessor mustChange(long userId) {
        return jwt().jwt(j -> j.subject(String.valueOf(userId)).claim("role", "STAFF").claim("pwd_change", true));
    }

    @Test
    void allowedEndpointsAreNotBlocked() throws Exception {
        long id = createUser(uniqueEmail("must"), DEFAULT_PASSWORD, "STAFF", "ACTIVE", true, null);

        mockMvc.perform(get("/api/me").with(mustChange(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        // Body sai vẫn tới được controller (400), nghĩa là không bị bộ lọc chặn
        mockMvc.perform(post("/api/me/password").with(mustChange(id))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        String logout = mockMvc.perform(post("/api/auth/logout").with(mustChange(id)).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        assertThat(logout).doesNotContain("PASSWORD_CHANGE_REQUIRED");
    }

    @Test
    void otherEndpointsAreBlocked() throws Exception {
        long id = createUser(uniqueEmail("blocked"), DEFAULT_PASSWORD, "STAFF", "ACTIVE", true, null);

        mockMvc.perform(post("/api/test/validation").with(mustChange(id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.local\",\"name\":\"A\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        mockMvc.perform(get("/api/admin/users").with(mustChange(id)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        mockMvc.perform(post("/api/auth/logout-all").with(mustChange(id)).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
    }

    @Test
    void normalTokenIsNotBlocked() throws Exception {
        long id = createUser(uniqueEmail("normal"), DEFAULT_PASSWORD, "STAFF");

        mockMvc.perform(post("/api/test/validation")
                        .with(jwt().jwt(j -> j.subject(String.valueOf(id)).claim("pwd_change", false)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.local\",\"name\":\"A\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void expiredAccessTokenDoesNotBreakRefresh() throws Exception {
        // Frontend có thể còn giữ access token cũ khi gọi refresh; server phải bỏ qua header đó ở /api/auth/*
        String email = uniqueEmail("stale");
        createUser(email, DEFAULT_PASSWORD, "STAFF");
        String setCookie = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeaders("Set-Cookie").stream()
                .filter(c -> c.startsWith("refresh_token=")).findFirst().orElseThrow();
        String refresh = setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));

        mockMvc.perform(post("/api/auth/refresh").with(csrf())
                        .header("Authorization", "Bearer het.han.roi")
                        .cookie(new jakarta.servlet.http.Cookie("refresh_token", refresh)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }
}
