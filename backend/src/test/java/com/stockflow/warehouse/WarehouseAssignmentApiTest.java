package com.stockflow.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * T022: Admin phân, gỡ Quản lý kho và Nhân viên kho (US2, FR-006 đến FR-008, FR-012, FR-013;
 * contract "Quản trị kho", research R8).
 */
class WarehouseAssignmentApiTest extends IntegrationTestBase {

    @Autowired
    ObjectMapper objectMapper;

    private long warehouseId;
    private String warehouseCode;
    private long staffId;

    @BeforeEach
    void setUp() {
        warehouseId = createWarehouse("AS");
        warehouseCode = jdbc.queryForObject("select code from warehouse where id = ?", String.class, warehouseId);
        staffId = createUser(uniqueEmail("assign-staff"), DEFAULT_PASSWORD, "STAFF");
    }

    private String membersPath(long warehouse, long user) {
        return "/api/admin/warehouses/" + warehouse + "/members/" + user;
    }

    private List<Map<String, Object>> events(String type, long target) {
        return jdbc.queryForList("""
                select actor_id, target_user_id, detail from security_event
                where type = ? and target_user_id = ? order by id
                """, type, target);
    }

    private boolean assigned(long warehouse, long user) {
        Integer n = jdbc.queryForObject(
                "select count(*) from warehouse_assignment where warehouse_id = ? and user_id = ?",
                Integer.class, warehouse, user);
        return n != null && n > 0;
    }

    @Test
    void assignIsIdempotentAndLogsOnlyTheFirstTime() throws Exception {
        mockMvc.perform(put(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        mockMvc.perform(put(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());

        assertThat(assigned(warehouseId, staffId)).isTrue();
        Long assignedBy = jdbc.queryForObject(
                "select assigned_by from warehouse_assignment where warehouse_id = ? and user_id = ?",
                Long.class, warehouseId, staffId);
        assertThat(assignedBy).isEqualTo(adminId());

        List<Map<String, Object>> logged = events("WAREHOUSE_ASSIGNED", staffId);
        assertThat(logged).hasSize(1);
        assertThat(((Number) logged.get(0).get("actor_id")).longValue()).isEqualTo(adminId());
        assertThat(logged.get(0).get("detail")).isEqualTo(warehouseCode);
    }

    @Test
    void unassignIsIdempotentAndLogsOnlyRealChanges() throws Exception {
        // gỡ người chưa được phân: 204, không ghi gì
        mockMvc.perform(delete(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        assertThat(events("WAREHOUSE_UNASSIGNED", staffId)).isEmpty();

        mockMvc.perform(put(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        mockMvc.perform(delete(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        mockMvc.perform(delete(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());

        assertThat(assigned(warehouseId, staffId)).isFalse();
        List<Map<String, Object>> logged = events("WAREHOUSE_UNASSIGNED", staffId);
        assertThat(logged).hasSize(1);
        assertThat(logged.get(0).get("detail")).isEqualTo(warehouseCode);
    }

    @Test
    void adminCannotBeAssigned() throws Exception {
        mockMvc.perform(put(membersPath(warehouseId, adminId())).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ADMIN_PROTECTED"));
        assertThat(assigned(warehouseId, adminId())).isFalse();
    }

    @Test
    void lockedAccountCanStillBeAssigned() throws Exception {
        long locked = createUser(uniqueEmail("assign-locked"), DEFAULT_PASSWORD, "MANAGER", "LOCKED", false, null);
        mockMvc.perform(put(membersPath(warehouseId, locked)).with(asAdmin())).andExpect(status().isNoContent());
        assertThat(assigned(warehouseId, locked)).isTrue();
    }

    @Test
    void missingUserOrWarehouseIsNotFound() throws Exception {
        long missing = 999_999_999L;
        mockMvc.perform(put(membersPath(warehouseId, missing)).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        mockMvc.perform(delete(membersPath(warehouseId, missing)).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        mockMvc.perform(put(membersPath(missing, staffId)).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        mockMvc.perform(delete(membersPath(missing, staffId)).with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        mockMvc.perform(get("/api/admin/users/" + missing + "/warehouses").with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    @Test
    void adminSeesWarehousesOfOneUser() throws Exception {
        long other = createWarehouse("AS2");
        long notMine = createWarehouse("AS3");
        mockMvc.perform(put(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        mockMvc.perform(put(membersPath(other, staffId)).with(asAdmin())).andExpect(status().isNoContent());

        String body = mockMvc.perform(get("/api/admin/users/" + staffId + "/warehouses").with(asAdmin()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Long> ids = new java.util.ArrayList<>();
        objectMapper.readTree(body).forEach(node -> ids.add(node.get("id").asLong()));
        assertThat(ids).containsExactlyInAnyOrder(warehouseId, other).doesNotContain(notMine);
    }

    @Test
    void changingRoleKeepsAssignments() throws Exception {
        mockMvc.perform(put(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/admin/users/" + staffId + "/role").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk());
        assertThat(assigned(warehouseId, staffId)).isTrue();
    }

    @Test
    void membersListShowsAssignedPeopleSortedByName() throws Exception {
        long manager = createUser(uniqueEmail("assign-manager"), DEFAULT_PASSWORD, "MANAGER");
        jdbc.update("update app_user set full_name = 'An Quản Lý' where id = ?", manager);
        jdbc.update("update app_user set full_name = 'Bình Nhân Viên' where id = ?", staffId);
        mockMvc.perform(put(membersPath(warehouseId, staffId)).with(asAdmin())).andExpect(status().isNoContent());
        mockMvc.perform(put(membersPath(warehouseId, manager)).with(asAdmin())).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/warehouses/" + warehouseId + "/members").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value(manager))
                .andExpect(jsonPath("$[0].fullName").value("An Quản Lý"))
                .andExpect(jsonPath("$[0].role").value("MANAGER"))
                .andExpect(jsonPath("$[1].userId").value(staffId));
        mockMvc.perform(get("/api/warehouses/" + warehouseId).with(asAdmin()))
                .andExpect(jsonPath("$.memberCount").value(2));
    }
}
