package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;

/** T014: xác nhận xuất trừ tồn kho đi, kho đến chưa có gì (US1). */
class TransferShipTest extends TransferTestBase {

    private void assertStillDraft(JsonNode transfer) throws Exception {
        JsonNode now = reloadTransfer(transfer);
        assertThat(now.get("status").asText()).isEqualTo("DRAFT");
        assertThat(now.get("shippedBy").isNull()).isTrue();
        assertThat(now.get("shippedAt").isNull()).isTrue();
    }

    @Test
    void shippingTakesFromTheSourceOnly() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);

        JsonNode shipped = createShipped(transfer(line(sku, 4)));

        assertThat(shipped.get("status").asText()).isEqualTo("IN_TRANSIT");
        assertThat(shipped.at("/shippedBy/id").asLong()).isEqualTo(staff);
        assertThat(shipped.get("shippedAt").isNull()).isFalse();
        // hết nháp thì không hiện tồn kho đi nữa: kho đến cũng xem được phiếu này (FR-012)
        assertThat(shipped.at("/lines/0/stockQuantity").isNull()).isTrue();
        assertThat(quantity(sku)).isEqualTo(6);
        assertThat(quantityAt(destination, sku)).isNull();
        Map<String, Object> entry = jdbc.queryForMap("""
                select change, balance_after, transfer_leg, document_line_id, confirmed_by from stock_ledger
                where warehouse_id = ? and sku_id = ? order by id desc limit 1
                """, warehouse, sku);
        assertThat(entry).containsEntry("change", -4).containsEntry("balance_after", 6L)
                .containsEntry("transfer_leg", "OUT").containsEntry("document_line_id", null)
                .containsEntry("confirmed_by", staff);
        assertLedgerMatchesStock(sku);
        assertThat(reloadTransfer(shipped)).isEqualTo(shipped);
    }

    @Test
    void everyShortSkuIsNamedAndNothingIsTaken() throws Exception {
        long little = createSku();
        long enough = createSku();
        long never = createSku();
        stockUp(little, 1);
        stockUp(enough, 50);
        JsonNode transfer = createTransfer(transfer(line(little, 3), line(enough, 5), line(never, 2)));

        ship(transfer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].quantity"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(skuCode(little) + ": cần 3, còn 1"))
                .andExpect(jsonPath("$.fieldErrors[1].field").value("lines[2].quantity"))
                .andExpect(jsonPath("$.fieldErrors[1].message").value(skuCode(never) + ": cần 2, còn 0"));

        assertStillDraft(transfer);
        assertThat(quantity(little)).isEqualTo(1);
        assertThat(quantity(enough)).isEqualTo(50);
        assertThat(quantity(never)).isNull();
        assertThat(ledgerCount(enough)).isEqualTo(1);
    }

    @Test
    void emptyTransferAndOldVersionAreRefused() throws Exception {
        JsonNode transfer = createTransfer(transfer());
        ship(transfer).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DOCUMENT_EMPTY"));
        send(HttpMethod.POST, transferPath(transfer) + "/ship",
                Map.of("version", transfer.get("version").asLong() + 1), asStaff())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_DATA"));
        send(HttpMethod.POST, transferPath(transfer) + "/ship", Map.of(), asStaff())
                .andExpect(status().isBadRequest());
        assertStillDraft(transfer);
    }

    @Test
    void thingsStoppedAfterTheDraftWasWrittenAreRefused() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode transfer = createTransfer(transfer(line(sku, 4)));

        jdbc.update("update sku set status = 'INACTIVE' where id = ?", sku);
        ship(transfer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATALOG_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].skuId"));
        jdbc.update("update sku set status = 'ACTIVE' where id = ?", sku);

        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", destination);
        ship(transfer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("toWarehouseId"));

        assertStillDraft(transfer);
        assertThat(quantity(sku)).isEqualTo(10);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_TRANSIT", "RECEIVED", "RETURNED", "CANCELLED"})
    void onlyADraftCanBeShippedAndTheMessageNamesWho(String status) throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode transfer = createTransfer(transfer(line(sku, 4)));
        moveTo(transfer.get("id").asLong(), status);
        String name = jdbc.queryForObject("select full_name from app_user where id = ?", String.class, staff);

        ship(transfer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_DRAFT"))
                .andExpect(jsonPath("$.message", containsString(name)));
        assertThat(quantity(sku)).isEqualTo(10);
    }

    /** Dòng thứ hai bị database từ chối giữa chừng: dòng thứ nhất đã ghi cũng phải trở lại như cũ (FR-022). */
    @Test
    void aFailureHalfwayChangesNothing() throws Exception {
        long a = createSku();
        long b = createSku();
        stockUp(a, 5);
        stockUp(b, 5);
        JsonNode transfer = createTransfer(transfer(line(a, 1), line(b, 1)));
        long secondLine = jdbc.queryForObject(
                "select id from stock_transfer_line where transfer_id = ? and sku_id = ?", Long.class,
                transfer.get("id").asLong(), b);
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, 1)", destination, b);
        jdbc.update("""
                insert into stock_ledger (warehouse_id, sku_id, transfer_line_id, transfer_leg, change, balance_after,
                        confirmed_by, confirmed_at)
                values (?, ?, ?, 'OUT', -1, 1, ?, now())
                """, destination, b, secondLine, staff);

        ship(transfer).andExpect(status().isInternalServerError());

        assertStillDraft(transfer);
        assertThat(quantity(a)).isEqualTo(5);
        assertThat(quantity(b)).isEqualTo(5);
        assertThat(ledgerCount(a)).isEqualTo(1);
    }
}
