package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** T015: tạo và sửa phiếu nhập nháp (US1). */
class ReceiptApiTest extends InventoryTestBase {

    private static LocalDate todayInVietnam() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private ResultActions postReceipt(Map<String, Object> body) throws Exception {
        return send(HttpMethod.POST, DOCUMENTS, body, asStaff());
    }

    private void rejected(Map<String, Object> body, String field) throws Exception {
        postReceipt(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
    }

    // ---- Tạo ----

    @Test
    void createsADraftWithoutTouchingStock() throws Exception {
        long a = createSku();
        long b = createSku();
        Map<String, Object> body = receipt(line(b, 20), line(a, 5));
        body.put("note", "  Giao buổi sáng  ");

        JsonNode document = create(body);

        assertThat(document.get("code").asText()).matches("PN-\\d{6,}");
        assertThat(document.get("kind").asText()).isEqualTo("RECEIPT");
        assertThat(document.get("reason").asText()).isEqualTo("SUPPLIER");
        assertThat(document.get("status").asText()).isEqualTo("DRAFT");
        assertThat(document.at("/warehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(document.at("/supplier/id").asLong()).isEqualTo(supplier);
        assertThat(document.get("note").asText()).isEqualTo("Giao buổi sáng");
        assertThat(document.at("/createdBy/id").asLong()).isEqualTo(staff);
        assertThat(document.get("confirmedBy").isNull()).isTrue();
        assertThat(document.get("compensates").isNull()).isTrue();
        assertThat(document.get("compensations").size()).isZero();
        assertThat(document.get("lines").findValuesAsText("skuId"))
                .containsExactly(String.valueOf(b), String.valueOf(a));
        JsonNode first = document.at("/lines/0");
        assertThat(first.get("skuCode").asText()).isEqualTo(skuCode(b));
        assertThat(first.get("productName").asText()).isEqualTo("Sản phẩm test");
        assertThat(first.get("unit").asText()).isEqualTo("đôi");
        assertThat(first.get("usable").asBoolean()).isTrue();
        assertThat(first.get("quantity").asInt()).isEqualTo(20);
        assertThat(quantity(a)).isNull();
        assertThat(quantity(b)).isNull();
        assertThat(reload(document)).isEqualTo(document);
    }

    @Test
    void everyDocumentGetsItsOwnNumber() throws Exception {
        String first = create(receipt()).get("code").asText();
        String second = create(receipt()).get("code").asText();
        assertThat(Long.parseLong(second.substring(3))).isGreaterThan(Long.parseLong(first.substring(3)));
    }

    @Test
    void aDraftMayHaveNoLinesAndDefaultsToToday() throws Exception {
        LocalDate before = todayInVietnam();
        JsonNode document = create(receipt());
        assertThat(document.get("lines").size()).isZero();
        assertThat(LocalDate.parse(document.get("documentDate").asText())).isBetween(before, todayInVietnam());
    }

    @Test
    void aPastDateIsAllowed() throws Exception {
        Map<String, Object> body = receipt();
        body.put("documentDate", "2026-01-05");
        assertThat(create(body).get("documentDate").asText()).isEqualTo("2026-01-05");
    }

    // ---- Validate ----

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "1000001", "99999999999999999999"})
    void quantityMustBeAWholeNumberInRange(String quantity) throws Exception {
        rejected(receipt(line(createSku(), 1), line(createSku(), new java.math.BigDecimal(quantity))),
                "lines[1].quantity");
    }

    @Test
    void quantityOfOneMillionIsAllowed() throws Exception {
        create(receipt(line(createSku(), 1_000_000)));
    }

    @Test
    void missingQuantityAndSkuAreReportedOnTheirLine() throws Exception {
        rejected(receipt(line(createSku(), null)), "lines[0].quantity");
        Map<String, Object> noSku = line(1, 1);
        noSku.put("skuId", null);
        rejected(receipt(noSku), "lines[0].skuId");
    }

    @Test
    void repeatedOrUnknownSkuIsReportedOnItsLine() throws Exception {
        long sku = createSku();
        rejected(receipt(line(sku, 1), line(createSku(), 1), line(sku, 2)), "lines[2].skuId");
        rejected(receipt(line(sku, 1), line(999_999_999L, 1)), "lines[1].skuId");
    }

    @Test
    void moreThanTwoHundredLinesAreRejected() throws Exception {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (long i = 1; i <= 201; i++) {
            lines.add(line(900_000_000L + i, 1));
        }
        Map<String, Object> body = receipt();
        body.put("lines", lines);
        rejected(body, "lines");
    }

    @Test
    void tomorrowAndLongNotesAreRejected() throws Exception {
        Map<String, Object> tomorrow = receipt();
        tomorrow.put("documentDate", todayInVietnam().plusDays(2).toString());
        rejected(tomorrow, "documentDate");

        Map<String, Object> note = receipt();
        note.put("note", "x".repeat(501));
        rejected(note, "note");
        note.put("note", "x".repeat(500));
        create(note);
    }

    @Test
    void supplierGoesWithSupplierReceiptsOnly() throws Exception {
        Map<String, Object> missing = receipt();
        missing.remove("supplierId");
        rejected(missing, "supplierId");

        Map<String, Object> unknown = receipt();
        unknown.put("supplierId", 999_999_999L);
        rejected(unknown, "supplierId");

        Map<String, Object> opening = opening();
        opening.put("supplierId", supplier);
        rejected(opening, "supplierId");

        assertThat(create(opening()).get("supplier").isNull()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CUSTOMER", "OTHER", "COMPENSATION", "GIFT"})
    void reasonMustBeAReceiptReasonStaffMayChoose(String reason) throws Exception {
        Map<String, Object> body = receipt();
        body.put("reason", reason);
        body.put("note", "Ghi chú");
        rejected(body, "reason");
    }

    // ---- Ngừng sử dụng ----

    @Test
    void inactiveCatalogItemsAreRefusedAndEveryLineIsListed() throws Exception {
        long good = createSku();
        long stoppedSku = createSku();
        long stoppedProduct = createSku();
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", stoppedSku);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)",
                stoppedProduct);

        postReceipt(receipt(line(good, 1), line(stoppedSku, 1), line(stoppedProduct, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATALOG_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].skuId"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString(skuCode(stoppedSku))))
                .andExpect(jsonPath("$.fieldErrors[1].field").value("lines[2].skuId"));

        jdbc.update("update supplier set status = 'INACTIVE' where id = ?", supplier);
        postReceipt(receipt(line(good, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATALOG_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("supplierId"));
    }

    @Test
    void inactiveWarehouseIsForbidden() throws Exception {
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", warehouse);
        postReceipt(receipt()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    // ---- Sửa ----

    @Test
    void oneSaveCanAddRemoveReorderAndChangeLines() throws Exception {
        long a = createSku();
        long b = createSku();
        long c = createSku();
        JsonNode document = create(receipt(line(a, 1), line(b, 2)));

        Map<String, Object> body = patch(document, line(c, 3), line(b, 9));
        body.put("reason", "OPENING");
        body.put("supplierId", null);
        body.put("note", "Đếm lại");
        body.put("documentDate", "2026-02-01");
        JsonNode saved = read(update(document, body).andExpect(status().isOk()));

        assertThat(saved.get("lines").findValuesAsText("skuId")).containsExactly(String.valueOf(c), String.valueOf(b));
        assertThat(saved.get("lines").findValuesAsText("quantity")).containsExactly("3", "9");
        assertThat(saved.get("reason").asText()).isEqualTo("OPENING");
        assertThat(saved.get("supplier").isNull()).isTrue();
        assertThat(saved.get("note").asText()).isEqualTo("Đếm lại");
        assertThat(saved.get("documentDate").asText()).isEqualTo("2026-02-01");
        assertThat(saved.get("code")).isEqualTo(document.get("code"));
        assertThat(reload(document)).isEqualTo(saved);
    }

    @Test
    void changingOnlyALineStillMakesOldVersionsStale() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt(line(sku, 1)));

        JsonNode saved = read(update(document, patch(document, line(sku, 2))).andExpect(status().isOk()));
        assertThat(saved.get("version").asLong()).isGreaterThan(document.get("version").asLong());

        update(document, patch(document, line(sku, 3))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
        assertThat(reload(document).at("/lines/0/quantity").asInt()).isEqualTo(2);
    }

    @Test
    void savingChecksTheSameRulesAsCreating() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt(line(sku, 1)));

        update(document, patch(document, line(sku, 1), line(sku, 1))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].skuId"));
        Map<String, Object> noVersion = patch(document, line(sku, 1));
        noVersion.remove("version");
        update(document, noVersion).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        Map<String, Object> noDate = patch(document, line(sku, 1));
        noDate.remove("documentDate");
        update(document, noDate).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("documentDate"));

        // dòng đã có từ trước khi SKU ngừng cũng bị chặn (FR-011)
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", sku);
        update(document, patch(document, line(sku, 5))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATALOG_INACTIVE"));
    }

    @Test
    void theWarehouseCannotBeChanged() throws Exception {
        long other = createWarehouse("INV2");
        assignToWarehouse(other, staff);
        JsonNode document = create(receipt());
        Map<String, Object> body = patch(document);
        body.put("warehouseId", other);
        body.put("kind", "ISSUE");

        JsonNode saved = read(update(document, body).andExpect(status().isOk()));
        assertThat(saved.at("/warehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(saved.get("kind").asText()).isEqualTo("RECEIPT");
    }

    @Test
    void aColleagueInTheSameWarehouseCanContinueTheDraft() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt());
        long colleague = createStaff(warehouse);

        JsonNode saved = read(send(HttpMethod.PATCH, path(document), patch(document, line(sku, 7)),
                asRole(colleague, "STAFF")).andExpect(status().isOk()));
        assertThat(saved.at("/createdBy/id").asLong()).isEqualTo(staff);
        assertThat(saved.at("/updatedBy/id").asLong()).isEqualTo(colleague);
    }

    // ---- Danh sách cơ bản ----

    @Test
    void listShowsNewestFirstWithLineCounts() throws Exception {
        JsonNode older = create(receipt(line(createSku(), 1), line(createSku(), 1)));
        JsonNode newer = create(opening());

        JsonNode page = read(send(HttpMethod.GET, DOCUMENTS + "?kind=RECEIPT&size=1", null, asStaff())
                .andExpect(status().isOk()));
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.at("/content/0/id")).isEqualTo(newer.get("id"));
        assertThat(page.at("/content/0/supplier").isNull()).isTrue();

        JsonNode second = read(send(HttpMethod.GET, DOCUMENTS + "?kind=RECEIPT&size=1&page=1", null, asStaff()))
                .at("/content/0");
        assertThat(second.get("id")).isEqualTo(older.get("id"));
        assertThat(second.get("lineCount").asInt()).isEqualTo(2);
        assertThat(second.at("/supplier/name").asText()).isEqualTo("NCC test");
        assertThat(second.at("/createdBy/id").asLong()).isEqualTo(staff);

        assertThat(read(send(HttpMethod.GET, DOCUMENTS + "?kind=ISSUE", null, asStaff()))
                .get("totalElements").asInt()).isZero();
    }
}
