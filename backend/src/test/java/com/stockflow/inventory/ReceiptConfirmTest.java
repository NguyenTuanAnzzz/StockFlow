package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** T016: xác nhận phiếu nhập làm tăng tồn, hoặc không đổi gì cả (US1). */
class ReceiptConfirmTest extends InventoryTestBase {

    private void refused(ResultActions result, String code, JsonNode document) throws Exception {
        result.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
        assertThat(reload(document).get("status").asText()).isEqualTo("DRAFT");
    }

    @Test
    void confirmingAddsToStockAndWritesOneLedgerEntryPerLine() throws Exception {
        long a = createSku();
        long b = createSku();
        createConfirmed(receipt(line(a, 5)));

        JsonNode confirmed = createConfirmed(receipt(line(a, 20), line(b, 3)));

        assertThat(confirmed.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(confirmed.at("/confirmedBy/id").asLong()).isEqualTo(staff);
        assertThat(confirmed.get("confirmedAt").isNull()).isFalse();
        assertThat(confirmed.at("/lines/0/stockQuantity").asInt()).isEqualTo(25);
        assertThat(quantity(a)).isEqualTo(25);
        assertThat(quantity(b)).isEqualTo(3);
        assertThat(ledgerCount(a)).isEqualTo(2);
        assertThat(ledgerCount(b)).isEqualTo(1);
        assertLedgerMatchesStock(a);
        assertLedgerMatchesStock(b);
        assertThat(reload(confirmed)).isEqualTo(confirmed);
    }

    @Test
    void emptyDocumentIsRefused() throws Exception {
        JsonNode document = create(receipt());
        refused(confirm(document), "DOCUMENT_EMPTY", document);
    }

    @Test
    void anOldVersionIsRefused() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt(line(sku, 1)));
        update(document, patch(document, line(sku, 2))).andExpect(status().isOk());
        refused(confirm(document), "STALE_DATA", document);
        assertThat(quantity(sku)).isNull();
    }

    @Test
    void itemsStoppedAfterTheDraftWasWrittenAreRefused() throws Exception {
        long good = createSku();
        long stopped = createSku();
        JsonNode document = create(receipt(line(good, 1), line(stopped, 1)));
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", stopped);

        refused(confirm(document).andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].skuId"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString(skuCode(stopped)))),
                "CATALOG_INACTIVE", document);

        jdbc.update("update sku set status = 'ACTIVE' where id = ?", stopped);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)", good);
        refused(confirm(document), "CATALOG_INACTIVE", document);

        jdbc.update("update product set status = 'ACTIVE' where id = (select product_id from sku where id = ?)", good);
        jdbc.update("update supplier set status = 'INACTIVE' where id = ?", supplier);
        refused(confirm(document).andExpect(jsonPath("$.fieldErrors[0].field").value("supplierId")),
                "CATALOG_INACTIVE", document);
        assertThat(quantity(good)).isNull();
    }

    @Test
    void aConfirmedDocumentIsFinal() throws Exception {
        long sku = createSku();
        JsonNode draft = create(receipt(line(sku, 4)));
        JsonNode confirmed = read(confirm(draft).andExpect(status().isOk()));

        // người bấm sau, dù cầm bản cũ, biết ai đã xác nhận thay vì chỉ thấy "dữ liệu đã cũ"
        for (JsonNode seen : new JsonNode[] {draft, confirmed}) {
            confirm(seen).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_DRAFT"))
                    .andExpect(jsonPath("$.message", containsString("Người dùng test")))
                    .andExpect(jsonPath("$.message", containsString("xác nhận")));
            update(seen, patch(seen, line(sku, 9))).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_DRAFT"));
        }
        assertThat(quantity(sku)).isEqualTo(4);
        assertThat(ledgerCount(sku)).isEqualTo(1);
    }

    @Test
    void openingStockIsOnlyForSkusWithoutHistoryInThisWarehouse() throws Exception {
        long fresh = createSku();
        long used = createSku();
        long other = createSku();
        createConfirmed(receipt(line(used, 5)));

        JsonNode document = create(opening(line(fresh, 1), line(used, 2), line(other, 3)));
        refused(confirm(document).andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].skuId"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString(skuCode(used)))),
                "OPENING_NOT_FIRST", document);
        assertThat(quantity(fresh)).isNull();
        assertThat(quantity(used)).isEqualTo(5);
        assertThat(quantity(other)).isNull();

        createConfirmed(opening(line(fresh, 1), line(other, 3)));
        assertThat(quantity(fresh)).isEqualTo(1);
        // sau tồn ban đầu vẫn nhập hàng bình thường
        createConfirmed(receipt(line(fresh, 2)));
        assertThat(quantity(fresh)).isEqualTo(3);
    }

    /** Dòng thứ hai bị database từ chối giữa chừng: dòng thứ nhất đã ghi cũng phải trở lại như cũ (FR-020). */
    @Test
    void aFailureHalfwayChangesNothing() throws Exception {
        long a = createSku();
        long b = createSku();
        createConfirmed(receipt(line(a, 5)));
        JsonNode document = create(receipt(line(a, 1), line(b, 1)));
        long secondLine = jdbc.queryForObject(
                "select id from stock_document_line where document_id = ? and sku_id = ?", Long.class,
                document.get("id").asLong(), b);
        long elsewhere = createWarehouse("INV3");
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, 1)", elsewhere, b);
        jdbc.update("""
                insert into stock_ledger (warehouse_id, sku_id, document_line_id, change, balance_after,
                        confirmed_by, confirmed_at)
                values (?, ?, ?, 1, 1, ?, now())
                """, elsewhere, b, secondLine, staff);

        confirm(document).andExpect(status().isInternalServerError());

        assertThat(reload(document).get("status").asText()).isEqualTo("DRAFT");
        assertThat(quantity(a)).isEqualTo(5);
        assertThat(ledgerCount(a)).isEqualTo(1);
        assertThat(quantity(b)).isNull();
    }
}
