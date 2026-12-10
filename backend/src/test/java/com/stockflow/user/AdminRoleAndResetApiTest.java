package com.stockflow.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** T045: đổi vai trò, đặt lại mật khẩu tạm (US2.3, US2.5, FR-006, FR-016, FR-020). */
class AdminRoleAndResetApiTest extends IntegrationTestBase {

    private static final String NEW_TEMP = "DatLai2026";

    private ResultActions changeRole(long id, String role) throws Exception {
        return mockMvc.perform(patch("/api/admin/users/{id}/role", id).with(asAdmin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"" + role + "\"}"));
    }

    private ResultActions reset(long id, String password) throws Exception {
        return mockMvc.perform(post("/api/admin/users/{id}/reset-password", id).with(asAdmin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"temporaryPassword\":\"" + password + "\"}"));
    }

    @Test
    void changesRoleBetweenManagerAndStaff() throws Exception {
        long id = createUser(uniqueEmail("role"), DEFAULT_PASSWORD, "STAFF");

        changeRole(id, "MANAGER").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MANAGER"));
        changeRole(id, "STAFF").andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STAFF"));

        assertThat(jdbc.queryForList("""
                select detail from security_event where type = 'ROLE_CHANGED' and target_user_id = ? and actor_id = ?
                order by id
                """, String.class, id, adminId())).containsExactly("STAFF → MANAGER", "MANAGER → STAFF");
    }

    @Test
    void cannotPromoteToAdminOrTouchAdmin() throws Exception {
        long id = createUser(uniqueEmail("promote"), DEFAULT_PASSWORD, "STAFF");

        changeRole(id, "ADMIN")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        changeRole(adminId(), "MANAGER")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADMIN_PROTECTED"));
        reset(adminId(), NEW_TEMP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADMIN_PROTECTED"));
    }

    @Test
    void unknownUserIsNotFound() throws Exception {
        changeRole(999_999, "STAFF").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        reset(999_999, NEW_TEMP).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/admin/users/{id}", 999_999).with(asAdmin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void resetPasswordRevokesSessionsUnblocksAndRequiresChange() throws Exception {
        String email = uniqueEmail("reset");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        jdbc.update("""
                insert into refresh_token (user_id, token_hash, created_at, expires_at)
                values (?, ?, now(), now() + interval '7 days')
                """, id, String.format("%064d", id));
        jdbc.update("update app_user set failed_login_count = 3, login_blocked_until = now() + interval '10 minutes'"
                + " where id = ?", id);

        String body = reset(id, NEW_TEMP)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain(NEW_TEMP);

        assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id = ?", Integer.class, id))
                .isZero();
        assertThat(jdbc.queryForObject("""
                select failed_login_count = 0 and login_blocked_until is null and must_change_password
                from app_user where id = ?
                """, Boolean.class, id)).isTrue();
        Instant expires = jdbc.queryForObject("select temp_password_expires_at from app_user where id = ?",
                java.sql.Timestamp.class, id).toInstant();
        assertThat(Duration.between(Instant.now(), expires))
                .isBetween(Duration.ofDays(7).minusMinutes(1), Duration.ofDays(7));
        assertThat(jdbc.queryForObject("""
                select count(*) from security_event where type = 'PASSWORD_RESET' and target_user_id = ? and actor_id = ?
                """, Integer.class, id, adminId())).isEqualTo(1);

        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, NEW_TEMP)))
                .andExpect(status().isOk());
    }

    @Test
    void resetWithWeakPasswordIsRejected() throws Exception {
        long id = createUser(uniqueEmail("weak"), DEFAULT_PASSWORD, "STAFF");
        reset(id, "abcdefgh").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
    }

    @Test
    void getUserById() throws Exception {
        String email = uniqueEmail("detail");
        long id = createUser(email, DEFAULT_PASSWORD, "MANAGER");
        mockMvc.perform(get("/api/admin/users/{id}", id).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.role").value("MANAGER"));
    }
}
