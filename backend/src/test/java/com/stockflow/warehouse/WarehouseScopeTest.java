package com.stockflow.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.stockflow.support.IntegrationTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * T023: phạm vi kho (US2, FR-009 đến FR-011, FR-014, SC-001, SC-002; research R1, R2, R10).
 * Dạng bảng: mỗi endpoint nhận {id} kho × mỗi vai trò MANAGER, STAFF × {được phân, không được phân, không tồn tại}.
 * Tính năng sau thêm endpoint theo kho thì thêm dòng vào {@link #warehouseEndpoints()}.
 */
class WarehouseScopeTest extends IntegrationTestBase {

    private static final long MISSING_WAREHOUSE = 999_999_999L;

    @Autowired
    ObjectMapper objectMapper;

    private long mine;
    private long other;

    @BeforeEach
    void warehouses() {
        mine = createWarehouse("SC-A");
        other = createWarehouse("SC-B");
    }

    /** Mọi endpoint đọc nhận {id} kho trong contract "Kho" (SC-001). */
    static Stream<String> warehouseEndpoints() {
        return Stream.of("/api/warehouses/{id}", "/api/warehouses/{id}/members");
    }

    static Stream<Arguments> endpointsByRole() {
        return warehouseEndpoints().flatMap(path -> Stream.of(Arguments.of(path, "MANAGER"),
                Arguments.of(path, "STAFF")));
    }

    private long userWithRole(String role) {
        return createUser(uniqueEmail("scope-" + role.toLowerCase()), DEFAULT_PASSWORD, role);
    }

    private static String at(String path, long warehouseId) {
        return path.replace("{id}", String.valueOf(warehouseId));
    }

    /** Bỏ phần thay đổi theo request để so hai câu trả lời lỗi (research R2). */
    private JsonNode errorWithoutVolatileFields(String body) throws Exception {
        ObjectNode node = (ObjectNode) objectMapper.readTree(body);
        node.remove("timestamp");
        node.remove("path");
        return node;
    }

    @ParameterizedTest(name = "{1} {0}")
    @MethodSource("endpointsByRole")
    void assignedWarehouseIsReadableOthersAreForbiddenWithIdenticalBodies(String path, String role) throws Exception {
        long userId = userWithRole(role);
        assignToWarehouse(mine, userId);
        RequestPostProcessor who = asRole(userId, role);

        mockMvc.perform(get(at(path, mine)).with(who)).andExpect(status().isOk());

        String notAssigned = mockMvc.perform(get(at(path, other)).with(who))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andReturn().getResponse().getContentAsString();
        String missing = mockMvc.perform(get(at(path, MISSING_WAREHOUSE)).with(who))
                .andExpect(status().isForbidden())
                .andReturn().getResponse().getContentAsString();
        assertThat(errorWithoutVolatileFields(missing)).isEqualTo(errorWithoutVolatileFields(notAssigned));
    }

    @ParameterizedTest(name = "{1} {0}")
    @MethodSource("endpointsByRole")
    void unassignTakesEffectOnTheVeryNextRequestWithTheSameToken(String path, String role) throws Exception {
        long userId = userWithRole(role);
        assignToWarehouse(mine, userId);
        RequestPostProcessor sameToken = asRole(userId, role);
        mockMvc.perform(get(at(path, mine)).with(sameToken)).andExpect(status().isOk());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/admin/warehouses/" + mine + "/members/" + userId).with(asAdmin()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(at(path, mine)).with(sameToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("roles")
    void listContainsOnlyAssignedWarehouses(String role) throws Exception {
        long userId = userWithRole(role);
        RequestPostProcessor who = asRole(userId, role);

        mockMvc.perform(get("/api/warehouses").with(who).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));

        assignToWarehouse(mine, userId);
        String body = mockMvc.perform(get("/api/warehouses").with(who).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(ids(objectMapper.readTree(body).get("content"))).containsExactly(mine);
    }

    static Stream<String> roles() {
        return Stream.of("MANAGER", "STAFF");
    }

    @Test
    void adminSeesEveryWarehouse() throws Exception {
        String body = mockMvc.perform(get("/api/warehouses").with(asAdmin()).param("size", "100"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(ids(objectMapper.readTree(body).get("content"))).contains(mine, other);
        for (String path : warehouseEndpoints().toList()) {
            mockMvc.perform(get(at(path, other)).with(asAdmin())).andExpect(status().isOk());
            mockMvc.perform(get(at(path, MISSING_WAREHOUSE)).with(asAdmin()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        }
    }

    /** FR-014: đồng nghiệp chỉ thấy họ tên và vai trò; email, trạng thái, ngày phân chỉ Admin thấy. */
    @Test
    void onlyAdminSeesMemberEmail() throws Exception {
        long staffId = userWithRole("STAFF");
        long managerId = userWithRole("MANAGER");
        mockMvc.perform(put("/api/admin/warehouses/" + mine + "/members/" + staffId).with(asAdmin()))
                .andExpect(status().isNoContent());
        assignToWarehouse(mine, managerId);

        mockMvc.perform(get("/api/warehouses/" + mine + "/members").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").exists())
                .andExpect(jsonPath("$[0].status").exists())
                .andExpect(jsonPath("$[0].assignedAt").exists());

        mockMvc.perform(get("/api/warehouses/" + mine + "/members").with(asRole(managerId, "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].fullName").exists())
                .andExpect(jsonPath("$[0].role").exists())
                .andExpect(jsonPath("$[0].email").doesNotExist())
                .andExpect(jsonPath("$[0].status").doesNotExist())
                .andExpect(jsonPath("$[0].assignedAt").doesNotExist());
    }

    private static List<Long> ids(JsonNode array) {
        List<Long> ids = new ArrayList<>();
        array.forEach(node -> ids.add(node.get("id").asLong()));
        return ids;
    }
}
