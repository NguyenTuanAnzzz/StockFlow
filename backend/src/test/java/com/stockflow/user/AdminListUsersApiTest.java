package com.stockflow.user;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;

/** T046: GET /api/admin/users lọc q, role, status, phân trang. */
class AdminListUsersApiTest extends IntegrationTestBase {

    @Test
    void filtersByQueryRoleStatusAndPaginates() throws Exception {
        String tag = "list" + System.nanoTime();
        createUser(tag + "-a@test.local", DEFAULT_PASSWORD, "STAFF");
        createUser(tag + "-b@test.local", DEFAULT_PASSWORD, "STAFF");
        createUser(tag + "-c@test.local", DEFAULT_PASSWORD, "MANAGER");
        createUser(tag + "-d@test.local", DEFAULT_PASSWORD, "STAFF", "LOCKED", false, null);

        mockMvc.perform(get("/api/admin/users").param("q", tag.toUpperCase()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content[*].email", everyItem(containsString(tag))))
                // mới tạo trước
                .andExpect(jsonPath("$.content[0].email").value(tag + "-d@test.local"));

        mockMvc.perform(get("/api/admin/users").param("q", tag).param("role", "STAFF").param("status", "ACTIVE")
                        .with(asAdmin()))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].role", everyItem(is("STAFF"))))
                .andExpect(jsonPath("$.content[*].status", everyItem(is("ACTIVE"))));

        mockMvc.perform(get("/api/admin/users").param("q", tag).param("size", "3").param("page", "1")
                        .with(asAdmin()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void searchMatchesFullNameAndOversizedPageIsCapped() throws Exception {
        mockMvc.perform(get("/api/admin/users").param("q", "Người dùng test").param("size", "1000")
                        .with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void invalidFilterIsValidationFailed() throws Exception {
        mockMvc.perform(get("/api/admin/users").param("role", "OWNER").with(asAdmin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void nonAdminIsForbidden() throws Exception {
        long staff = createUser(uniqueEmail("staff"), DEFAULT_PASSWORD, "STAFF");
        mockMvc.perform(get("/api/admin/users").with(asRole(staff, "STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
