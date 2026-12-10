package com.stockflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** T026: tạm chặn sau 5 lần sai (FR-010, research R6). */
class LoginThrottleTest extends IntegrationTestBase {

    private static final String WRONG = "Sai123456";

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(email, password)));
    }

    private int failedCount(long id) {
        return jdbc.queryForObject("select failed_login_count from app_user where id = ?", Integer.class, id);
    }

    private int events(String type, long id) {
        return jdbc.queryForObject("select count(*) from security_event where type = ? and target_user_id = ?",
                Integer.class, type, id);
    }

    @Test
    void fiveWrongAttemptsBlockEvenTheCorrectPassword() throws Exception {
        String email = uniqueEmail("block");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");

        for (int i = 0; i < 4; i++) {
            login(email, WRONG).andExpect(status().isUnauthorized());
        }
        assertThat(failedCount(id)).isEqualTo(4);

        // lần sai thứ 5 kích hoạt tạm chặn ngay
        login(email, WRONG)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("LOGIN_BLOCKED"))
                .andExpect(jsonPath("$.retryAfterSeconds").isNumber());

        login(email, DEFAULT_PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("LOGIN_BLOCKED"))
                .andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.greaterThan(840), org.hamcrest.Matchers.lessThanOrEqualTo(900))));

        assertThat(events("LOGIN_FAILED", id)).isEqualTo(5);
        assertThat(events("LOGIN_BLOCKED", id)).isEqualTo(2);
    }

    @Test
    void attemptsWhileBlockedDoNotIncreaseCounter() throws Exception {
        String email = uniqueEmail("blocked-count");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        jdbc.update("update app_user set login_blocked_until = now() + interval '10 minutes' where id = ?", id);

        login(email, WRONG).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("LOGIN_BLOCKED"));
        login(email, WRONG).andExpect(status().isForbidden());

        assertThat(failedCount(id)).isZero();
    }

    @Test
    void blockExpiresAfterFifteenMinutes() throws Exception {
        String email = uniqueEmail("unblock");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        jdbc.update("update app_user set login_blocked_until = now() - interval '1 second' where id = ?", id);

        login(email, DEFAULT_PASSWORD).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select login_blocked_until is null from app_user where id = ?",
                Boolean.class, id)).isTrue();
    }

    @Test
    void correctPasswordResetsCounter() throws Exception {
        String email = uniqueEmail("reset");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");

        for (int i = 0; i < 4; i++) {
            login(email, WRONG).andExpect(status().isUnauthorized());
        }
        login(email, DEFAULT_PASSWORD).andExpect(status().isOk());
        assertThat(failedCount(id)).isZero();

        // sau khi về 0, thêm 4 lần sai vẫn chưa bị chặn
        for (int i = 0; i < 4; i++) {
            login(email, WRONG).andExpect(status().isUnauthorized());
        }
        login(email, DEFAULT_PASSWORD).andExpect(status().isOk());
    }

    @Test
    void parallelWrongAttemptsAreCountedExactly() throws Exception {
        String email = uniqueEmail("parallel");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");

        int threads = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Integer> attempt = () -> {
                    start.await();
                    return login(email, WRONG).andReturn().getResponse().getStatus();
                };
                results.add(pool.submit(attempt));
            }
            start.countDown();
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(401);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(failedCount(id)).isEqualTo(threads);
    }
}
