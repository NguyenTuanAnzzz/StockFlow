package com.stockflow.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockflow.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/** T004: lỗi chỉ đúng dòng hàng và lỗi đợi khóa quá lâu (contract tính năng 3, research R4, R11). */
class DocumentErrorMappingTest extends IntegrationTestBase {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"lines\":[{},{},{\"quantity\":\"abc\"}]} | lines[2].quantity",
            "{\"lines\":[{\"skuId\":\"x\"}]}            | lines[0].skuId",
            "{\"lines\":[{},5]}                         | lines[1]",
            "{\"warehouseId\":\"abc\"}                  | warehouseId"})
    void wrongJsonTypeReportsTheFullFieldPath(String body, String field) throws Exception {
        mockMvc.perform(post("/api/test/document/body").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field));
    }

    @ParameterizedTest
    @ValueSource(strings = {"lock-timeout", "deadlock"})
    void waitingTooLongForALockBecomesResourceBusy(String path) throws Exception {
        mockMvc.perform(post("/api/test/document/" + path).with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_BUSY"));
    }

    @Test
    void everyFailedLineIsListedWithItsOwnMessage() throws Exception {
        mockMvc.perform(post("/api/test/document/line-errors").with(asAdmin()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.message").value("Không đủ hàng để xuất 2 SKU"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[1].field").value("lines[3].quantity"))
                .andExpect(jsonPath("$.fieldErrors[1].message").value("B: cần 2, còn 0"));
    }
}
