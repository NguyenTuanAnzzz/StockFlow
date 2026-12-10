package com.stockflow.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import java.sql.Timestamp;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** T054: GET /api/admin/security-events (FR-029, FR-030, FR-035, US6.6, US6.7). */
class SecurityEventApiTest extends IntegrationTestBase {

    private static final Instant T1 = Instant.parse("2026-03-01T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-03-02T08:00:00Z");
    private static final Instant T3 = Instant.parse("2026-03-03T08:00:00Z");

    private long insertEvent(String type, Long actor, Long target, String email, Instant at) {
        return jdbc.queryForObject("""
                insert into security_event (type, actor_id, target_user_id, target_email, ip_address, detail, occurred_at)
                values (?, ?, ?, ?, '203.0.113.5', null, ?) returning id
                """, Long.class, type, actor, target, email, Timestamp.from(at));
    }

    @Test
    void filtersByUserNewestFirstWithActorAndTargetDetails() throws Exception {
        String email = uniqueEmail("log");
        long user = createUser(email, DEFAULT_PASSWORD, "STAFF");
        long other = createUser(uniqueEmail("log-other"), DEFAULT_PASSWORD, "STAFF");
        long admin = adminId();

        long created = insertEvent("USER_CREATED", admin, user, email, T1);
        long failed = insertEvent("LOGIN_FAILED", null, user, email, T2);
        long changed = insertEvent("PASSWORD_CHANGED", user, user, email, T3);
        insertEvent("LOGIN_FAILED", null, other, "khac@test.local", T3);

        mockMvc.perform(get("/api/admin/security-events").param("userId", String.valueOf(user)).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.content[0].id").value(changed))
                .andExpect(jsonPath("$.content[1].id").value(failed))
                .andExpect(jsonPath("$.content[2].id").value(created))
                .andExpect(jsonPath("$.content[2].type").value("USER_CREATED"))
                .andExpect(jsonPath("$.content[2].actor.id").value(admin))
                .andExpect(jsonPath("$.content[2].actor.email").isString())
                .andExpect(jsonPath("$.content[2].targetUser.id").value(user))
                .andExpect(jsonPath("$.content[2].targetUser.email").value(email))
                .andExpect(jsonPath("$.content[2].ipAddress").value("203.0.113.5"))
                .andExpect(jsonPath("$.content[2].occurredAt").value("2026-03-01T08:00:00Z"))
                .andExpect(jsonPath("$.content[1].actor").doesNotExist());
    }

    @Test
    void filtersByTypeAndTimeRange() throws Exception {
        String email = uniqueEmail("range");
        long user = createUser(email, DEFAULT_PASSWORD, "STAFF");
        insertEvent("LOGIN_FAILED", null, user, email, T1);
        long middle = insertEvent("LOGIN_FAILED", null, user, email, T2);
        insertEvent("LOGIN_SUCCESS", user, user, email, T2);
        insertEvent("LOGIN_FAILED", null, user, email, T3);

        mockMvc.perform(get("/api/admin/security-events").with(asAdmin())
                        .param("userId", String.valueOf(user))
                        .param("type", "LOGIN_FAILED")
                        .param("from", "2026-03-02T00:00:00Z")
                        .param("to", "2026-03-03T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(middle))
                .andExpect(jsonPath("$.content[*].type", everyItem(is("LOGIN_FAILED"))));
    }

    @Test
    void paginatesAndCapsPageSize() throws Exception {
        String email = uniqueEmail("pages");
        long user = createUser(email, DEFAULT_PASSWORD, "STAFF");
        for (int i = 0; i < 3; i++) {
            insertEvent("LOGIN_FAILED", null, user, email, T1.plusSeconds(i));
        }
        mockMvc.perform(get("/api/admin/security-events").with(asAdmin())
                        .param("userId", String.valueOf(user)).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/admin/security-events").with(asAdmin()).param("size", "5000"))
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void invalidFiltersAreValidationFailed() throws Exception {
        mockMvc.perform(get("/api/admin/security-events").with(asAdmin()).param("type", "HACKED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(get("/api/admin/security-events").with(asAdmin()).param("from", "hom-qua"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/admin/security-events").with(asAdmin())
                        .param("from", "2026-03-03T00:00:00Z").param("to", "2026-03-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
    }

    @Test
    void managerAndStaffAreForbidden() throws Exception {
        long manager = createUser(uniqueEmail("m"), DEFAULT_PASSWORD, "MANAGER");
        long staff = createUser(uniqueEmail("s"), DEFAULT_PASSWORD, "STAFF");
        mockMvc.perform(get("/api/admin/security-events").with(asRole(manager, "MANAGER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/security-events").with(asRole(staff, "STAFF")))
                .andExpect(status().isForbidden());
    }

    @Test
    void eventsCannotBeEditedOrDeletedEvenByAdmin() throws Exception {
        String email = uniqueEmail("immutable");
        long user = createUser(email, DEFAULT_PASSWORD, "STAFF");
        long id = insertEvent("LOGIN_FAILED", null, user, email, T1);

        for (var req : new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] {
                delete("/api/admin/security-events/{id}", id),
                put("/api/admin/security-events/{id}", id).contentType("application/json").content("{}"),
                patch("/api/admin/security-events/{id}", id).contentType("application/json").content("{}"),
                delete("/api/admin/security-events")}) {
            int status = mockMvc.perform(req.with(asAdmin())).andReturn().getResponse().getStatus();
            assertThat(status).isIn(404, 405);
        }
        assertThat(jdbc.queryForObject("select count(*) from security_event where id = ?", Integer.class, id))
                .isEqualTo(1);
    }
}
