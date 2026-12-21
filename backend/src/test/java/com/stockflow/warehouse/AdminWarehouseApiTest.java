package com.stockflow.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** T011: Admin tạo và quản lý kho (US1, FR-001 đến FR-005, FR-027, FR-028; contract "Quản trị kho"). */
class AdminWarehouseApiTest extends IntegrationTestBase {

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    TestWarehouseClosingCheck closingCheck;

    private static String uniqueCode(String prefix) {
        String suffix = Long.toString(System.nanoTime(), 36).toUpperCase();
        return prefix + "-" + suffix.substring(Math.max(0, suffix.length() - 8));
    }

    private static String createJson(String code, String name, String address) {
        return "{\"code\":" + quote(code) + ",\"name\":" + quote(name) + ",\"address\":" + quote(address) + "}";
    }

    private static String quote(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private JsonNode create(String code) throws Exception {
        String body = mockMvc.perform(post("/api/admin/warehouses").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(code, "Kho Hà Nội", "12 Láng Hạ, Hà Nội")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    @Test
    void adminCreatesWarehouseAndCodeIsStoredUppercase() throws Exception {
        String code = uniqueCode("dn");

        mockMvc.perform(post("/api/admin/warehouses").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("  " + code + " ", "Kho Đà Nẵng", "1 Bạch Đằng, Đà Nẵng")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code.toUpperCase()))
                .andExpect(jsonPath("$.name").value("Kho Đà Nẵng"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.memberCount").value(0))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdBy.id").value(adminId()))
                .andExpect(jsonPath("$.createdBy.fullName").isNotEmpty())
                .andExpect(jsonPath("$.updatedBy.id").value(adminId()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void duplicateCodeIsRejectedIgnoringCase() throws Exception {
        String code = uniqueCode("HN");
        create(code);

        mockMvc.perform(post("/api/admin/warehouses").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(code.toLowerCase(), "Kho khác", "Địa chỉ khác")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_CODE_TAKEN"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
    }

    /** SC-005: hai Admin tạo cùng mã cùng lúc thì đúng một người thành công. */
    @Test
    void concurrentCreatesWithSameCodeLetExactlyOneWin() throws Exception {
        String code = uniqueCode("SS");
        String json = createJson(code, "Kho song song", "Địa chỉ");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mockMvc.perform(post("/api/admin/warehouses").with(asAdmin())
                                    .contentType(MediaType.APPLICATION_JSON).content(json))
                            .andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : results) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from warehouse where code = ?", Integer.class, code))
                .isEqualTo(1);
    }

    @Test
    void invalidInputGivesFieldErrors() throws Exception {
        String longName = "x".repeat(101);
        mockMvc.perform(post("/api/admin/warehouses").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("KHO MOI", "  ", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'code')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'address')]").exists());

        mockMvc.perform(post("/api/admin/warehouses").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("A", longName, "Địa chỉ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'code')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'name')]").exists());
    }

    @Test
    void updateChangesNameAndAddressButNeverCode() throws Exception {
        JsonNode created = create(uniqueCode("UP"));
        long id = created.get("id").asLong();
        String code = created.get("code").asText();

        mockMvc.perform(patch("/api/admin/warehouses/" + id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"KHAC-01\",\"name\":\"Kho Hà Nội 2\",\"address\":\"Số 2\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.name").value("Kho Hà Nội 2"))
                .andExpect(jsonPath("$.address").value("Số 2"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void updateWithOldVersionIsStale() throws Exception {
        long id = create(uniqueCode("VR")).get("id").asLong();
        String body = "{\"name\":\"Tên mới\",\"address\":\"Địa chỉ mới\",\"version\":0}";

        mockMvc.perform(patch("/api/admin/warehouses/" + id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/admin/warehouses/" + id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
    }

    @Test
    void updateWithoutVersionIsRejected() throws Exception {
        long id = create(uniqueCode("NV")).get("id").asLong();

        mockMvc.perform(patch("/api/admin/warehouses/" + id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tên\",\"address\":\"Địa chỉ\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'version')]").exists());
    }

    @Test
    void deactivateAndActivateAreIdempotent() throws Exception {
        long id = create(uniqueCode("ST")).get("id").asLong();

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/admin/warehouses/" + id + "/deactivate").with(asAdmin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("INACTIVE"))
                    .andExpect(jsonPath("$.version").value(1));
        }
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/admin/warehouses/" + id + "/activate").with(asAdmin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("ACTIVE"))
                    .andExpect(jsonPath("$.version").value(2));
        }
    }

    /** FR-003a: còn hàng, phiếu nháp hoặc hàng đang chuyển thì không ngừng được (research R4). */
    @Test
    void deactivateIsRefusedWhileClosingCheckReportsBlockers() throws Exception {
        long id = create(uniqueCode("BL")).get("id").asLong();
        closingCheck.block(id, "còn 3 phiếu nháp");
        try {
            mockMvc.perform(post("/api/admin/warehouses/" + id + "/deactivate").with(asAdmin()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_EMPTY"))
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("còn 3 phiếu nháp")));
        } finally {
            closingCheck.unblock(id);
        }
        assertThat(jdbc.queryForObject("select status from warehouse where id = ?", String.class, id))
                .isEqualTo("ACTIVE");
    }

    @Test
    void missingWarehouseIsNotFoundForAdmin() throws Exception {
        mockMvc.perform(get("/api/warehouses/999999999").with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        mockMvc.perform(post("/api/admin/warehouses/999999999/deactivate").with(asAdmin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        mockMvc.perform(patch("/api/admin/warehouses/999999999").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tên\",\"address\":\"Địa chỉ\",\"version\":0}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
    }

    @Test
    void adminListFiltersByCodeOrNameAndStatus() throws Exception {
        String code = uniqueCode("LS");
        long id = create(code).get("id").asLong();
        mockMvc.perform(post("/api/admin/warehouses/" + id + "/deactivate").with(asAdmin()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/warehouses").param("q", code.toLowerCase()).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].code").value(code));
        mockMvc.perform(get("/api/warehouses").param("q", code).param("status", "ACTIVE").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/warehouses/" + id).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
    }
}
