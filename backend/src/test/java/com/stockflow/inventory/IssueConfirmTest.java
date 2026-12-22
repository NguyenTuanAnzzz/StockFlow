package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** T037: xác nhận phiếu xuất làm giảm tồn; thiếu hàng thì không đổi gì (US2). */
class IssueConfirmTest extends InventoryTestBase {

    @Test
    void confirmingTakesFromStockAndWritesANegativeLedgerEntry() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 10)));

        JsonNode confirmed = createConfirmed(issue(line(sku, 4)));

        assertThat(confirmed.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(confirmed.at("/confirmedBy/id").asLong()).isEqualTo(staff);
        assertThat(confirmed.at("/lines/0/stockQuantity").asInt()).isEqualTo(6);
        assertThat(quantity(sku)).isEqualTo(6);
        Map<String, Object> entry = jdbc.queryForMap(
                "select change, balance_after from stock_ledger where warehouse_id = ? and sku_id = ? "
                        + "order by id desc limit 1", warehouse, sku);
        assertThat(((Number) entry.get("change")).longValue()).isEqualTo(-4);
        assertThat(((Number) entry.get("balance_after")).longValue()).isEqualTo(6);
        assertLedgerMatchesStock(sku);
    }

    @Test
    void theLastPieceCanBeIssued() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 3)));
        createConfirmed(issue(line(sku, 3)));
        assertThat(quantity(sku)).isZero();
        assertLedgerMatchesStock(sku);
    }

    @Test
    void everyShortSkuIsNamedAndNothingIsTaken() throws Exception {
        long shortSku = createSku();
        long enough = createSku();
        long never = createSku();
        createConfirmed(receipt(line(shortSku, 6), line(enough, 50)));
        JsonNode document = create(issue(line(shortSku, 7), line(enough, 5), line(never, 2)));

        confirm(document).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.message").value("Không đủ hàng để xuất 2 SKU"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].quantity"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(skuCode(shortSku) + ": cần 7, còn 6"))
                .andExpect(jsonPath("$.fieldErrors[1].field").value("lines[2].quantity"))
                .andExpect(jsonPath("$.fieldErrors[1].message").value(skuCode(never) + ": cần 2, còn 0"));

        assertThat(reload(document).get("status").asText()).isEqualTo("DRAFT");
        assertThat(quantity(shortSku)).isEqualTo(6);
        assertThat(quantity(enough)).isEqualTo(50);
        // SKU chưa từng có ở kho không để lại dòng tồn 0, nếu không trang Tồn kho sẽ hiện hàng chưa từng nhập
        assertThat(quantity(never)).isNull();
        assertThat(ledgerCount(enough)).isEqualTo(1);
    }

    @Test
    void stockIsCheckedWhenConfirmingNotWhenDrafting() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 10)));
        JsonNode first = create(issue(line(sku, 8)));
        JsonNode second = create(issue(line(sku, 8)));
        confirm(first).andExpect(status().isOk());

        confirm(second).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value(skuCode(sku) + ": cần 8, còn 2"));
        JsonNode draft = reload(second);
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.get("confirmedBy").isNull()).isTrue();
        assertThat(quantity(sku)).isEqualTo(2);

        // nhập thêm rồi xác nhận lại chính phiếu đó
        createConfirmed(receipt(line(sku, 6)));
        confirm(second).andExpect(status().isOk());
        assertThat(quantity(sku)).isZero();
        assertLedgerMatchesStock(sku);
    }

    @Test
    void anEmptyIssueIsRefused() throws Exception {
        confirm(create(issue())).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_EMPTY"));
    }
}
