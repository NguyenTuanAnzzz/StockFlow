package com.stockflow.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** T062: khóa / mở khóa tài khoản (US5, FR-018, FR-019, FR-020, data-model.md app_user.status). */
class AdminLockApiTest extends IntegrationTestBase {

    private ResultActions lock(long id) throws Exception {
        return mockMvc.perform(post("/api/admin/users/{id}/lock", id).with(asAdmin()));
    }

    private ResultActions unlock(long id) throws Exception {
        return mockMvc.perform(post("/api/admin/users/{id}/unlock", id).with(asAdmin()));
    }

    private String loginAndGetRefreshToken(String email) throws Exception {
        String setCookie = mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("refresh_token=")).findFirst().orElseThrow();
        return setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
    }

    private ResultActions refresh(String token) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh").with(csrf()).cookie(new Cookie("refresh_token", token)));
    }

    private int eventCount(String type, long target) {
        return jdbc.queryForObject("""
                select count(*) from security_event where type = ? and target_user_id = ? and actor_id = ?
                """, Integer.class, type, target, adminId());
    }

    @Test
    void lockCutsSessionsAndBlocksLogin() throws Exception {
        String email = uniqueEmail("lock");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String phone = loginAndGetRefreshToken(email);
        loginAndGetRefreshToken(email);

        lock(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));

        assertThat(jdbc.queryForObject("select status from app_user where id = ?", String.class, id))
                .isEqualTo("LOCKED");
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id = ?", Integer.class, id))
                .isZero();
        assertThat(eventCount("USER_LOCKED", id)).isEqualTo(1);

        refresh(phone).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    @Test
    void lockingTwiceIsHarmlessAndRecordedOnce() throws Exception {
        long id = createUser(uniqueEmail("lock-twice"), DEFAULT_PASSWORD, "MANAGER");
        lock(id).andExpect(status().isOk());
        lock(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));
        assertThat(eventCount("USER_LOCKED", id)).isEqualTo(1);
    }

    @Test
    void unlockRestoresLoginButOldSessionStaysDead() throws Exception {
        String email = uniqueEmail("unlock");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        String oldSession = loginAndGetRefreshToken(email);

        lock(id).andExpect(status().isOk());
        unlock(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(eventCount("USER_UNLOCKED", id)).isEqualTo(1);
        refresh(oldSession).andExpect(status().isUnauthorized());
        loginAndGetRefreshToken(email);
    }

    @Test
    void adminCannotBeLockedOrUnlocked() throws Exception {
        lock(adminId()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ADMIN_PROTECTED"));
        unlock(adminId()).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ADMIN_PROTECTED"));
        assertThat(jdbc.queryForObject("select status from app_user where id = ?", String.class, adminId()))
                .isEqualTo("ACTIVE");
    }

    @Test
    void unknownUserIsNotFound() throws Exception {
        lock(999_999).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        unlock(999_999).andExpect(status().isNotFound());
    }

    @Test
    void lockedUserCannotChangePasswordWithStillValidAccessToken() throws Exception {
        long id = createUser(uniqueEmail("locked-pwd"), DEFAULT_PASSWORD, "STAFF");
        lock(id).andExpect(status().isOk());

        mockMvc.perform(post("/api/me/password").with(asRole(id, "STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + DEFAULT_PASSWORD + "\",\"newPassword\":\"MoiHoan2027\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }
}
