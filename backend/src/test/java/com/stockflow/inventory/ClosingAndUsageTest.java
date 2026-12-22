package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** T019: hai quy tắc của tính năng 2 chạy với phiếu và tồn kho thật (FR-037, FR-038, research R8). */
class ClosingAndUsageTest extends InventoryTestBase {

    private ResultActions deactivate() throws Exception {
        return send(HttpMethod.POST, "/api/admin/warehouses/" + warehouse + "/deactivate", null, asAdmin());
    }

    private ResultActions editSku(long sku, String code, String unit) throws Exception {
        Long version = jdbc.queryForObject("select version from sku where id = ?", Long.class, sku);
        return send(HttpMethod.PATCH, "/api/skus/" + sku,
                Map.of("code", code, "variant", "Đen", "unit", unit, "version", version), asRole(adminId(), "MANAGER"));
    }

    private ResultActions deleteSku(long sku) throws Exception {
        return send(HttpMethod.DELETE, "/api/skus/" + sku, null, asRole(adminId(), "MANAGER"));
    }

    private boolean isUsed(long sku) throws Exception {
        return read(send(HttpMethod.GET, "/api/skus/" + sku, null, asStaff())).get("used").asBoolean();
    }

    @Test
    void warehouseWithDraftsCannotBeClosed() throws Exception {
        create(receipt());
        create(receipt());
        deactivate().andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_EMPTY"))
                .andExpect(jsonPath("$.message", containsString("còn 2 phiếu nháp")))
                .andExpect(jsonPath("$.message", not(containsString("tồn kho"))));
    }

    @Test
    void warehouseWithStockCannotBeClosed() throws Exception {
        createConfirmed(receipt(line(createSku(), 1), line(createSku(), 1)));
        deactivate().andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("còn tồn kho ở 2 SKU")))
                .andExpect(jsonPath("$.message", not(containsString("phiếu nháp"))));
    }

    @Test
    void warehouseWithHistoryButNoStockLeftCanBeClosed() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 1)));
        jdbc.update("update stock set quantity = 0 where warehouse_id = ?", warehouse);
        deactivate().andExpect(status().isOk()).andExpect(jsonPath("$.status").value("INACTIVE"));
    }

    @Test
    void skuOnADraftIsUsedUntilItLeavesTheDraft() throws Exception {
        long sku = createSku();
        assertThat(isUsed(sku)).isFalse();
        JsonNode document = create(receipt(line(sku, 1)));
        assertThat(isUsed(sku)).isTrue();

        for (ResultActions refused : List.of(editSku(sku, uniqueCode("NEW"), "đôi"),
                editSku(sku, skuCode(sku), "hộp"), deleteSku(sku))) {
            refused.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SKU_IN_USE"));
        }

        update(document, patch(document)).andExpect(status().isOk());
        assertThat(isUsed(sku)).isFalse();
        editSku(sku, uniqueCode("NEW"), "hộp").andExpect(status().isOk());
        deleteSku(sku).andExpect(status().isNoContent());
    }

    @RepeatedTest(15)
    void creatingADocumentAndClosingTheWarehouseExcludeEachOther() throws Exception {
        List<ResultActions> results = together(
                () -> send(HttpMethod.POST, DOCUMENTS, receipt(), asStaff()), this::deactivate);

        int created = statusOf(results.get(0));
        int closed = statusOf(results.get(1));
        assertThat(List.of(created, closed)).isIn(List.of(201, 409), List.of(403, 200));
        long drafts = jdbc.queryForObject("select count(*) from stock_document where warehouse_id = ?", Long.class,
                warehouse);
        String status = jdbc.queryForObject("select status from warehouse where id = ?", String.class, warehouse);
        assertThat(status).isEqualTo(drafts == 0 ? "INACTIVE" : "ACTIVE");
    }

    @RepeatedTest(15)
    void puttingASkuOnADocumentAndRenamingItExcludeEachOther() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt());

        List<ResultActions> results = together(
                () -> update(document, patch(document, line(sku, 1))),
                () -> editSku(sku, uniqueCode("NEW"), "đôi"));

        // đổi mã xong rồi mới lên phiếu thì hợp lệ: phiếu mang mã mới. Lên phiếu trước thì không đổi được nữa.
        assertThat(statusOf(results.get(0))).isEqualTo(200);
        String codeOnDocument = read(results.get(0)).at("/lines/0/skuCode").asText();
        assertThat(codeOnDocument).isEqualTo(skuCode(sku));
        assertThat(statusOf(results.get(1))).isEqualTo(codeOnDocument.startsWith("NEW") ? 200 : 409);
    }

    @RepeatedTest(15)
    void puttingASkuOnADocumentAndDeletingItExcludeEachOther() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt());

        List<ResultActions> results = together(
                () -> update(document, patch(document, line(sku, 1))), () -> deleteSku(sku));

        assertThat(List.of(statusOf(results.get(0)), statusOf(results.get(1))))
                .isIn(List.of(200, 409), List.of(400, 204));
    }
}
