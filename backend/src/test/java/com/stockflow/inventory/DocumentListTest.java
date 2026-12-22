package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T052: lọc, tìm và chia trang danh sách phiếu (US6, FR-013). */
class DocumentListTest extends InventoryTestBase {

    private long otherWarehouse;
    private String draftReceipt;
    private String confirmedReceipt;
    private String draftIssue;
    private String elsewhere;

    /** Bốn phiếu, tạo lần lượt: nháp nhập, nhập đã xác nhận, nháp xuất, nháp nhập ở kho thứ hai. */
    @BeforeEach
    void documents() throws Exception {
        otherWarehouse = createWarehouse("INV7");
        assignToWarehouse(otherWarehouse, staff);
        long sku = createSku();
        draftReceipt = code(create(dated(receipt(line(sku, 1)), "2026-03-01")));
        confirmedReceipt = code(createConfirmed(dated(opening(line(sku, 5)), "2026-03-05")));
        draftIssue = code(create(dated(issue(line(sku, 1)), "2026-03-10")));
        Map<String, Object> body = dated(receipt(line(sku, 1)), "2026-03-05");
        body.put("warehouseId", otherWarehouse);
        elsewhere = code(create(body));
    }

    private static Map<String, Object> dated(Map<String, Object> body, String date) {
        body.put("documentDate", date);
        return body;
    }

    private static String code(JsonNode document) {
        return document.get("code").asText();
    }

    /** params: tên và giá trị xen kẽ. */
    private ResultActions list(RequestPostProcessor who, Object... params) throws Exception {
        MockHttpServletRequestBuilder request = get(DOCUMENTS).with(who);
        for (int i = 0; i < params.length; i += 2) {
            request.param((String) params[i], String.valueOf(params[i + 1]));
        }
        return mockMvc.perform(request);
    }

    private List<String> found(Object... params) throws Exception {
        List<String> codes = new ArrayList<>();
        read(list(asStaff(), params).andExpect(status().isOk())).get("content").forEach(d -> codes.add(code(d)));
        return codes;
    }

    @Test
    void newestFirstWithoutFilters() throws Exception {
        assertThat(found()).containsExactly(elsewhere, draftIssue, confirmedReceipt, draftReceipt);
    }

    @Test
    void eachFilterWorksAlone() throws Exception {
        assertThat(found("kind", "ISSUE")).containsExactly(draftIssue);
        assertThat(found("reason", "OPENING")).containsExactly(confirmedReceipt);
        assertThat(found("warehouseId", otherWarehouse)).containsExactly(elsewhere);
        assertThat(found("status", "CONFIRMED")).containsExactly(confirmedReceipt);
        assertThat(found("status", "CANCELLED")).isEmpty();
    }

    @Test
    void theDateRangeUsesTheDocumentDateAndIncludesBothEnds() throws Exception {
        assertThat(found("from", "2026-03-05")).containsExactly(elsewhere, draftIssue, confirmedReceipt);
        assertThat(found("to", "2026-03-05")).containsExactly(elsewhere, confirmedReceipt, draftReceipt);
        assertThat(found("from", "2026-03-05", "to", "2026-03-05")).containsExactly(elsewhere, confirmedReceipt);
        assertThat(found("from", "2026-03-06", "to", "2026-03-09")).isEmpty();
        assertThat(found("from", "-999999999-01-01", "to", "+999999999-12-31")).hasSize(4);
        assertThat(found("from", "+999999999-12-31")).isEmpty();
    }

    @Test
    void filtersCombine() throws Exception {
        assertThat(found("kind", "RECEIPT", "status", "DRAFT", "warehouseId", warehouse))
                .containsExactly(draftReceipt);
        assertThat(found("kind", "RECEIPT", "from", "2026-03-05", "status", "DRAFT")).containsExactly(elsewhere);
        assertThat(found("kind", "ISSUE", "q", draftReceipt)).isEmpty();
    }

    @Test
    void searchMatchesPartOfTheNumberIgnoringCase() throws Exception {
        assertThat(found("q", confirmedReceipt)).containsExactly(confirmedReceipt);
        assertThat(found("q", "  " + confirmedReceipt.toLowerCase() + " ")).containsExactly(confirmedReceipt);
        assertThat(found("q", confirmedReceipt.substring(3))).contains(confirmedReceipt);
        assertThat(found("q", "px-")).containsExactly(draftIssue);
        assertThat(found("q", " ")).hasSize(4);
        for (String notAWildcard : List.of("%", "_", "\\", "PN%")) {
            assertThat(found("q", notAWildcard)).isEmpty();
        }
    }

    @Test
    void pagesDoNotOverlapAndKeepTheFilter() throws Exception {
        JsonNode first = read(list(asStaff(), "kind", "RECEIPT", "size", 2).andExpect(status().isOk()));
        assertThat(first.get("totalElements").asInt()).isEqualTo(3);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(found("kind", "RECEIPT", "size", 2)).containsExactly(elsewhere, confirmedReceipt);
        assertThat(found("kind", "RECEIPT", "size", 2, "page", 1)).containsExactly(draftReceipt);
        assertThat(found("kind", "RECEIPT", "size", 2, "page", 2)).isEmpty();
    }

    @Test
    void aRangeThatEndsBeforeItStartsIsRejected() throws Exception {
        list(asStaff(), "from", "2026-03-06", "to", "2026-03-05").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
    }

    @ParameterizedTest
    @CsvSource({"kind,TRANSFER", "status,LOST", "reason,GIFT", "from,hôm qua", "warehouseId,HN01"})
    void unknownValuesAreRejectedOnTheirParameter(String name, String value) throws Exception {
        list(asStaff(), name, value).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value(name));
    }

    @Test
    void aWarehouseOutsideMyScopeIsForbidden() throws Exception {
        long hidden = createWarehouse("INV8");
        list(asStaff(), "warehouseId", hidden).andExpect(status().isForbidden());
        list(asStaff(), "warehouseId", Long.MAX_VALUE).andExpect(status().isForbidden());
        list(asAdmin(), "warehouseId", hidden).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        list(asAdmin(), "warehouseId", Long.MAX_VALUE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
    }
}
