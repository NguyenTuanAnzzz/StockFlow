package com.stockflow.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;

/** T004: lỗi optimistic locking và vi phạm unique được đổi thành mã 409 (contract tính năng 2, research R3, R6). */
class ConflictMappingTest extends IntegrationTestBase {

    private static String uniqueCode(String prefix) {
        String suffix = Long.toString(System.nanoTime(), 36).toUpperCase();
        return prefix + "-" + suffix.substring(Math.max(0, suffix.length() - 8));
    }

    @Test
    void optimisticLockFailureBecomesStaleData() throws Exception {
        mockMvc.perform(post("/api/test/conflict/stale").with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"))
                .andExpect(jsonPath("$.message").value("Dữ liệu đã được người khác thay đổi, hãy tải lại"));
    }

    @Test
    void duplicateWarehouseCodeBecomesWarehouseCodeTaken() throws Exception {
        mockMvc.perform(post("/api/test/conflict/warehouse-code/" + uniqueCode("HN")).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_CODE_TAKEN"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
    }

    @Test
    void duplicateSkuCodeBecomesSkuCodeTaken() throws Exception {
        mockMvc.perform(post("/api/test/conflict/sku-code/" + uniqueCode("SKU")).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_CODE_TAKEN"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
    }

    @Test
    void otherConstraintViolationIsNotReportedAsDuplicateCode() throws Exception {
        mockMvc.perform(post("/api/test/conflict/other").with(asAdmin()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }
}
