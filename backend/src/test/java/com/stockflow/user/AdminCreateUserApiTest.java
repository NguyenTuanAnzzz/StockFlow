package com.stockflow.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** T044: POST /api/admin/users (US2.1, US2.2, US2.6, FR-003, FR-004, FR-005a, FR-027, FR-033, FR-034). */
@ExtendWith(OutputCaptureExtension.class)
class AdminCreateUserApiTest extends IntegrationTestBase {

    private static final String TEMP = "TamThoi2026";

    @Autowired
    ObjectMapper objectMapper;

    private ResultActions create(String email, String role, String password) throws Exception {
        return mockMvc.perform(post("/api/admin/users").with(asAdmin())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "email", email, "fullName", "Nguyễn Văn An", "role", role, "temporaryPassword", password))));
    }

    @Test
    void createsManagerAndStaffWithTemporaryPassword(CapturedOutput output) throws Exception {
        for (String role : List.of("MANAGER", "STAFF")) {
            String email = uniqueEmail(role.toLowerCase());
            String body = create("  " + email.toUpperCase() + " ", role, TEMP)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.email").value(email))
                    .andExpect(jsonPath("$.fullName").value("Nguyễn Văn An"))
                    .andExpect(jsonPath("$.role").value(role))
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.mustChangePassword").value(true))
                    .andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain(TEMP);

            long id = objectMapper.readTree(body).get("id").asLong();
            Instant expires = jdbc.queryForObject("select temp_password_expires_at from app_user where id = ?",
                    java.sql.Timestamp.class, id).toInstant();
            assertThat(Duration.between(Instant.now(), expires))
                    .isBetween(Duration.ofDays(7).minusMinutes(1), Duration.ofDays(7));
            assertThat(jdbc.queryForObject("select created_by from app_user where id = ?", Long.class, id))
                    .isEqualTo(adminId());
            assertThat(jdbc.queryForObject("""
                    select count(*) from security_event
                    where type = 'USER_CREATED' and target_user_id = ? and actor_id = ? and detail not like ?
                    """, Integer.class, id, adminId(), "%" + TEMP + "%")).isEqualTo(1);

            // người dùng mới đăng nhập được bằng mật khẩu tạm
            mockMvc.perform(post("/api/auth/login").with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, TEMP)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.user.mustChangePassword").value(true));
        }
        assertThat(output.getAll()).doesNotContain(TEMP);
    }

    @Test
    void adminRoleIsRejected() throws Exception {
        create(uniqueEmail("admin2"), "ADMIN", TEMP)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("role"));
    }

    @Test
    void invalidFieldsAreRejected() throws Exception {
        mockMvc.perform(post("/api/admin/users").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "khong-phai-email", "fullName", "x".repeat(101),
                                "role", "STAFF", "temporaryPassword", TEMP))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'fullName')]").exists());

        create(uniqueEmail("weak"), "STAFF", "12345678")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_POLICY"));
    }

    @Test
    void duplicateEmailIgnoringCaseIsRejectedEvenIfLocked() throws Exception {
        String email = uniqueEmail("dup");
        createUser(email, DEFAULT_PASSWORD, "STAFF", "LOCKED", false, null);

        create(email.toUpperCase(), "MANAGER", TEMP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void parallelCreateWithSameEmailSucceedsOnce() throws Exception {
        String email = uniqueEmail("race");
        int threads = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Integer> statuses = new ArrayList<>();
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return create(email, "STAFF", TEMP).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            for (Future<Integer> r : results) {
                statuses.add(r.get());
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(statuses).containsOnly(201, 409);
        assertThat(statuses.stream().filter(s -> s == 201).count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from app_user where email = ?", Integer.class, email))
                .isEqualTo(1);
    }

    @Test
    void nonAdminCannotCreate() throws Exception {
        long staff = createUser(uniqueEmail("staff"), DEFAULT_PASSWORD, "STAFF");
        long manager = createUser(uniqueEmail("manager"), DEFAULT_PASSWORD, "MANAGER");

        for (var token : List.of(asRole(staff, "STAFF"), asRole(manager, "MANAGER"))) {
            mockMvc.perform(post("/api/admin/users").with(token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "email", uniqueEmail("x"), "fullName", "X", "role", "STAFF",
                                    "temporaryPassword", TEMP))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }
}
