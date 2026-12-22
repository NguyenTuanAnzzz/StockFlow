package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** T047: sửa phiếu đã xác nhận bằng phiếu bù ngược chiều (US5, FR-025 đến FR-029). */
class CompensationApiTest extends InventoryTestBase {

    @SafeVarargs
    private static Map<String, Object> correction(Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("note", "Đếm nhầm lúc nhận hàng");
        body.put("lines", List.of(lines));
        return body;
    }

    private ResultActions postCompensation(JsonNode original, Map<String, Object> body) throws Exception {
        return send(HttpMethod.POST, path(original) + "/compensations", body, asStaff());
    }

    @SafeVarargs
    private JsonNode compensate(JsonNode original, Map<String, Object>... lines) throws Exception {
        return read(postCompensation(original, correction(lines)).andExpect(status().isCreated()));
    }

    @SafeVarargs
    private JsonNode compensateAndConfirm(JsonNode original, Map<String, Object>... lines) throws Exception {
        return read(confirm(compensate(original, lines)).andExpect(status().isOk()));
    }

    private void rejected(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
    }

    private void notAllowed(JsonNode original, long sku) throws Exception {
        postCompensation(original, correction(line(sku, 1))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPENSATION_NOT_ALLOWED"));
    }

    private void cancelInDatabase(JsonNode document) {
        jdbc.update("update stock_document set status = 'CANCELLED', cancelled_by = ?, cancelled_at = now() where id = ?",
                staff, document.get("id").asLong());
    }

    @Test
    void aReceiptIsCompensatedByAnIssueAndBothPointAtEachOther() throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 20)));

        JsonNode draft = compensate(original, line(sku, 2));

        assertThat(draft.get("kind").asText()).isEqualTo("ISSUE");
        assertThat(draft.get("code").asText()).startsWith("PX-");
        assertThat(draft.get("reason").asText()).isEqualTo("COMPENSATION");
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.get("warehouse")).isEqualTo(original.get("warehouse"));
        assertThat(draft.at("/compensates/id")).isEqualTo(original.get("id"));
        assertThat(draft.at("/compensates/code")).isEqualTo(original.get("code"));
        assertThat(quantity(sku)).isEqualTo(20);

        JsonNode done = read(confirm(draft).andExpect(status().isOk()));

        assertThat(quantity(sku)).isEqualTo(18);
        assertThat(ledgerCount(sku)).isEqualTo(2);
        assertLedgerMatchesStock(sku);
        JsonNode after = reload(original);
        assertThat(after.get("compensations")).hasSize(1);
        assertThat(after.at("/compensations/0/id")).isEqualTo(done.get("id"));
        assertThat(after.at("/compensations/0/kind").asText()).isEqualTo("ISSUE");
        assertThat(after.at("/compensations/0/status").asText()).isEqualTo("CONFIRMED");
        // phiếu gốc giữ nguyên số lượng và phiên bản (FR-007)
        assertThat(after.at("/lines/0/quantity").asInt()).isEqualTo(20);
        assertThat(after.get("version")).isEqualTo(original.get("version"));
    }

    @Test
    void anIssueIsCompensatedByAReceiptWithoutASupplier() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 10)));
        JsonNode original = createConfirmed(issue(line(sku, 5)));

        JsonNode done = compensateAndConfirm(original, line(sku, 1));

        assertThat(done.get("kind").asText()).isEqualTo("RECEIPT");
        assertThat(done.get("code").asText()).startsWith("PN-");
        assertThat(done.get("supplier").isNull()).isTrue();
        assertThat(quantity(sku)).isEqualTo(6);
        assertLedgerMatchesStock(sku);
    }

    @Test
    void onlyAConfirmedOrdinaryDocumentCanBeCompensated() throws Exception {
        long sku = createSku();
        JsonNode draft = create(receipt(line(sku, 5)));
        notAllowed(draft, sku);

        cancelInDatabase(draft);
        notAllowed(draft, sku);

        JsonNode compensation = compensateAndConfirm(createConfirmed(receipt(line(sku, 5))), line(sku, 1));
        notAllowed(compensation, sku);
        assertThat(reload(compensation).get("compensations")).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void theNoteIsRequired(String note) throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 5)));
        Map<String, Object> body = correction(line(sku, 1));
        body.put("note", note);
        rejected(postCompensation(original, body), "note");

        JsonNode draft = compensate(original, line(sku, 1));
        Map<String, Object> edited = patch(draft, line(sku, 1));
        edited.put("note", note);
        rejected(update(draft, edited), "note");
    }

    @Test
    void onlySkusOfTheOriginalAreAccepted() throws Exception {
        long sku = createSku();
        long other = createSku();
        createConfirmed(receipt(line(other, 5)));
        JsonNode original = createConfirmed(receipt(line(sku, 5)));

        rejected(postCompensation(original, correction(line(sku, 1), line(other, 1))), "lines[1].skuId");

        JsonNode draft = compensate(original, line(sku, 1));
        rejected(update(draft, patch(draft, line(other, 1))), "lines[0].skuId");
        assertThat(reload(draft)).isEqualTo(draft);
    }

    @Test
    void quantitiesAndDatesFollowTheOrdinaryRules() throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 5)));
        rejected(postCompensation(original, correction(line(sku, 1.5))), "lines[0].quantity");
        rejected(postCompensation(original, correction(line(sku, 0))), "lines[0].quantity");
        rejected(postCompensation(original, correction(line(sku, 1), line(sku, 1))), "lines[1].skuId");
        Map<String, Object> future = correction(line(sku, 1));
        future.put("documentDate", "2999-01-01");
        rejected(postCompensation(original, future), "documentDate");
    }

    @Test
    void aDraftCompensationKeepsItsReason() throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 5)));
        JsonNode draft = compensate(original, line(sku, 1));

        Map<String, Object> changed = patch(draft, line(sku, 1));
        changed.put("reason", "CUSTOMER");
        rejected(update(draft, changed), "reason");

        JsonNode saved = read(update(draft, patch(draft, line(sku, 3))).andExpect(status().isOk()));
        assertThat(saved.get("reason").asText()).isEqualTo("COMPENSATION");
        assertThat(saved.at("/lines/0/quantity").asInt()).isEqualTo(3);
        assertThat(saved.at("/compensates/id")).isEqualTo(original.get("id"));
    }

    @Test
    void theTotalCannotExceedTheOriginal() throws Exception {
        long sku = createSku();
        long fine = createSku();
        createConfirmed(receipt(line(sku, 100)));
        JsonNode original = createConfirmed(receipt(line(fine, 5), line(sku, 20)));
        compensateAndConfirm(original, line(sku, 2));

        // nháp được lưu với số vượt, chỉ bị chặn lúc xác nhận
        JsonNode tooMuch = compensate(original, line(fine, 5), line(sku, 19));
        confirm(tooMuch).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMPENSATION_EXCEEDED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].quantity"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString("18")));
        assertThat(quantity(sku)).isEqualTo(118);
        assertThat(quantity(fine)).isEqualTo(5);
        assertThat(reload(tooMuch).get("status").asText()).isEqualTo("DRAFT");

        compensateAndConfirm(original, line(sku, 18));
        assertThat(quantity(sku)).isEqualTo(100);
        assertLedgerMatchesStock(sku);
    }

    @Test
    void stockStillCannotGoNegative() throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 20)));
        createConfirmed(issue(line(sku, 19)));

        confirm(compensate(original, line(sku, 2))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        assertThat(quantity(sku)).isEqualTo(1);
    }

    @Test
    void inactiveCatalogEntriesCanStillBeCompensated() throws Exception {
        long sku = createSku();
        long ofInactiveProduct = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 5), line(ofInactiveProduct, 5)));
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", sku);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)",
                ofInactiveProduct);
        jdbc.update("update supplier set status = 'INACTIVE' where id = ?", supplier);

        JsonNode draft = compensate(original, line(sku, 1), line(ofInactiveProduct, 1));
        JsonNode saved = read(update(draft, patch(draft, line(sku, 2), line(ofInactiveProduct, 1)))
                .andExpect(status().isOk()));
        confirm(saved).andExpect(status().isOk());

        assertThat(quantity(sku)).isEqualTo(3);
        assertThat(quantity(ofInactiveProduct)).isEqualTo(4);
    }

    @Test
    void onlyConfirmedCompensationsCount() throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 20)));
        assertThat(original.at("/lines/0/originalQuantity").isNull()).isTrue();
        assertThat(original.at("/lines/0/compensatedQuantity").asInt()).isZero();

        compensateAndConfirm(original, line(sku, 2));
        compensateAndConfirm(original, line(sku, 3));
        JsonNode draft = compensate(original, line(sku, 7));
        JsonNode cancelled = compensate(original, line(sku, 4));
        cancelInDatabase(cancelled);

        JsonNode after = reload(original);
        assertThat(after.at("/lines/0/compensatedQuantity").asInt()).isEqualTo(5);
        assertThat(after.at("/lines/0/originalQuantity").isNull()).isTrue();
        List<String> statuses = new ArrayList<>();
        after.get("compensations").forEach(ref -> statuses.add(ref.get("status").asText()));
        assertThat(statuses).containsExactly("CONFIRMED", "CONFIRMED", "DRAFT", "CANCELLED");

        JsonNode draftAfter = reload(draft);
        assertThat(draftAfter.at("/lines/0/originalQuantity").asInt()).isEqualTo(20);
        assertThat(draftAfter.at("/lines/0/compensatedQuantity").asInt()).isEqualTo(5);
        assertThat(draftAfter.get("compensations")).isEmpty();
    }

    @Test
    void twoCompensationsAtOnceCannotExceedTheOriginalTogether() throws Exception {
        for (int round = 0; round < 10; round++) {
            long sku = createSku();
            // đủ hàng cho cả hai, nên chỉ có quy tắc tổng bù chặn được
            createConfirmed(receipt(line(sku, 100)));
            JsonNode original = createConfirmed(receipt(line(sku, 20)));
            JsonNode a = compensate(original, line(sku, 15));
            JsonNode b = compensate(original, line(sku, 15));

            assertThat(together(() -> statusOf(confirm(a)), () -> statusOf(confirm(b))))
                    .as("round %d", round).containsExactlyInAnyOrder(200, 409);

            assertThat(quantity(sku)).isEqualTo(105);
            assertLedgerMatchesStock(sku);
        }
    }

    @Test
    void someoneOutsideTheWarehouseCannotCompensate() throws Exception {
        long sku = createSku();
        JsonNode original = createConfirmed(receipt(line(sku, 5)));
        long elsewhere = createStaff(createWarehouse("INV4"));

        send(HttpMethod.POST, path(original) + "/compensations", correction(line(sku, 1)), asRole(elsewhere, "STAFF"))
                .andExpect(status().isForbidden());
        assertThat(reload(original).get("compensations")).isEmpty();
    }
}
