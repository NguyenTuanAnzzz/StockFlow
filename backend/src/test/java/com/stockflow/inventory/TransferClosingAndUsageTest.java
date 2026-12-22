package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** T017: ngừng kho và "SKU đã có chứng từ" tính cả phiếu chuyển (FR-030, FR-031, research R8). */
class TransferClosingAndUsageTest extends TransferTestBase {

    private ResultActions deactivate(long warehouseId) throws Exception {
        return send(HttpMethod.POST, "/api/admin/warehouses/" + warehouseId + "/deactivate", null, asAdmin());
    }

    @Test
    void draftsBlockTheSourceButNotTheDestination() throws Exception {
        createTransfer(transfer());
        createTransfer(transfer());
        deactivate(warehouse).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_EMPTY"))
                .andExpect(jsonPath("$.message", containsString("còn 2 phiếu chuyển nháp")))
                .andExpect(jsonPath("$.message", not(containsString("đang chuyển"))));
        deactivate(destination).andExpect(status().isOk());
    }

    @Test
    void goodsOnTheWayBlockBothEnds() throws Exception {
        moveTo(createTransfer(transfer(line(createSku(), 1))).get("id").asLong(), "IN_TRANSIT");
        for (long end : new long[] {warehouse, destination}) {
            deactivate(end).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_EMPTY"))
                    .andExpect(jsonPath("$.message", containsString("còn 1 phiếu đang chuyển")))
                    .andExpect(jsonPath("$.message", not(containsString("nháp"))));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"RECEIVED", "RETURNED", "CANCELLED"})
    void finishedTransfersBlockNothing(String status) throws Exception {
        moveTo(createTransfer(transfer(line(createSku(), 1))).get("id").asLong(), status);
        deactivate(warehouse).andExpect(status().isOk());
        deactivate(destination).andExpect(status().isOk());
    }

    @Test
    void skuOnATransferIsUsed() throws Exception {
        long sku = createSku();
        JsonNode before = read(send(HttpMethod.GET, "/api/skus/" + sku, null, asStaff()));
        assertThat(before.get("used").asBoolean()).isFalse();

        createTransfer(transfer(line(sku, 1)));

        assertThat(read(send(HttpMethod.GET, "/api/skus/" + sku, null, asStaff())).get("used").asBoolean()).isTrue();
        send(HttpMethod.PATCH, "/api/skus/" + sku, Map.of("code", uniqueCode("NEW"), "variant", "Đen", "unit", "đôi",
                "version", before.get("version").asLong()), asRole(adminId(), "MANAGER"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SKU_IN_USE"));
        send(HttpMethod.DELETE, "/api/skus/" + sku, null, asRole(adminId(), "MANAGER"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SKU_IN_USE"));
    }
}
