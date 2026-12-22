package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;

/** T035: kho đến nhận thiếu, phần thiếu là hao hụt kèm lý do (US3). */
class TransferLossTest extends TransferTestBase {

    private static Map<String, Object> received(long sku, Object quantity, String reason, String note) {
        Map<String, Object> line = received(sku, quantity);
        line.put("lossReason", reason);
        line.put("lossNote", note);
        return line;
    }

    private JsonNode shipped(long sku, int quantity) throws Exception {
        stockUp(sku, quantity);
        return createShipped(transfer(line(sku, quantity)));
    }

    private int destinationLedgerCount(long sku) {
        return jdbc.queryForObject("select count(*) from stock_ledger where warehouse_id = ? and sku_id = ?",
                Integer.class, destination, sku);
    }

    private JsonNode listed(JsonNode transfer) throws Exception {
        for (JsonNode each : read(send(HttpMethod.GET, TRANSFERS + "?size=100", null, asReceiver())).get("content")) {
            if (each.get("id").equals(transfer.get("id"))) {
                return each;
            }
        }
        throw new AssertionError("Không thấy phiếu trong danh sách");
    }

    @Test
    void aShortLineAddsWhatArrivedAndRecordsTheRestAsLoss() throws Exception {
        long sku = createSku();
        JsonNode transfer = shipped(sku, 20);

        JsonNode view = read(receive(transfer, received(sku, 18, "DAMAGED", "  Rách thùng ")).andExpect(status().isOk()));

        assertThat(view.get("status").asText()).isEqualTo("RECEIVED");
        assertThat(view.at("/lines/0/quantity").asInt()).isEqualTo(20);
        assertThat(view.at("/lines/0/receivedQuantity").asInt()).isEqualTo(18);
        assertThat(view.at("/lines/0/lossQuantity").asInt()).isEqualTo(2);
        assertThat(view.at("/lines/0/lossReason").asText()).isEqualTo("DAMAGED");
        assertThat(view.at("/lines/0/lossNote").asText()).isEqualTo("Rách thùng");
        assertThat(quantityAt(destination, sku)).isEqualTo(18);
        assertThat(quantity(sku)).isZero();
        // Hao hụt không sinh dòng thẻ kho: kho đi có nhập và chuyển đi, kho đến có chuyển đến
        assertThat(ledgerCount(sku)).isEqualTo(2);
        assertThat(destinationLedgerCount(sku)).isEqualTo(1);
        assertThat(reloadTransfer(transfer).get("lines")).isEqualTo(view.get("lines"));
        assertThat(listed(transfer).get("lossTotal").asInt()).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"MISSING,", "DAMAGED,", "SHORT_SHIPPED,", "OTHER, Đổ nước"})
    void everyReasonIsAcceptedAndOnlyOtherNeedsANote(String reason, String note) throws Exception {
        long sku = createSku();
        JsonNode view = read(receive(shipped(sku, 3), received(sku, 1, reason, note)).andExpect(status().isOk()));
        assertThat(view.at("/lines/0/lossReason").asText()).isEqualTo(reason);
        assertThat(view.at("/lines/0/lossNote").isNull()).isEqualTo(note == null);
    }

    @Test
    void fullShortAndLostLinesCanShareATransfer() throws Exception {
        long full = createSku();
        long some = createSku();
        long none = createSku();
        for (long sku : new long[] {full, some, none}) {
            stockUp(sku, 5);
        }
        JsonNode transfer = createShipped(transfer(line(full, 5), line(some, 5), line(none, 5)));

        JsonNode view = read(receive(transfer, received(none, 0, "MISSING", null), received(full, 5),
                received(some, 3, "SHORT_SHIPPED", null)).andExpect(status().isOk()));

        assertThat(view.get("lines").findValuesAsText("lossQuantity")).containsExactly("0", "2", "5");
        assertThat(view.get("lines").findValuesAsText("lossReason"))
                .containsExactly("null", "SHORT_SHIPPED", "MISSING");
        assertThat(quantityAt(destination, full)).isEqualTo(5);
        assertThat(quantityAt(destination, some)).isEqualTo(3);
        assertThat(quantityAt(destination, none)).isNull();
        assertThat(destinationLedgerCount(none)).isZero();
        assertThat(listed(transfer).get("lossTotal").asInt()).isEqualTo(7);
    }

    @Test
    void nothingArrivedStillClosesTheTransfer() throws Exception {
        long sku = createSku();
        JsonNode view = read(receive(shipped(sku, 2), received(sku, 0, "MISSING", null)).andExpect(status().isOk()));

        assertThat(view.get("status").asText()).isEqualTo("RECEIVED");
        assertThat(view.at("/receivedBy/id").asLong()).isEqualTo(receiver);
        assertThat(view.get("receivedAt").isNull()).isFalse();
        assertThat(quantityAt(destination, sku)).isNull();
        assertThat(destinationLedgerCount(sku)).isZero();
    }

    /** Phiếu chuyển 4 mỗi dòng; dòng đầu luôn đúng để chắc lỗi nằm ở dòng thứ hai. */
    @ParameterizedTest(name = "nhận {0}, lý do {1}, ghi chú {2}")
    @CsvSource({
            "3, ,         ,          lossReason",
            "0, ,         Mất cả,    lossReason",
            "3, OTHER,    ,          lossNote",
            "3, OTHER,    '   ',     lossNote",
            "4, DAMAGED,  ,          lossReason",
            "4, ,         Đủ cả,     lossNote",
            "3, STOLEN,   ,          lossReason"})
    void theReasonMustMatchTheQuantity(int quantity, String reason, String note, String field) throws Exception {
        long good = createSku();
        long bad = createSku();
        stockUp(good, 4);
        stockUp(bad, 4);
        JsonNode transfer = createShipped(transfer(line(good, 4), line(bad, 4)));

        receive(transfer, received(good, 4), received(bad, quantity, reason, note)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1]." + field));

        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
        assertThat(quantityAt(destination, good)).isNull();
    }

    @Test
    void theNoteHoldsUpToTwoHundredCharacters() throws Exception {
        long sku = createSku();
        JsonNode transfer = shipped(sku, 4);
        receive(transfer, received(sku, 3, "DAMAGED", "ệ".repeat(201))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].lossNote"));
        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
        receive(transfer, received(sku, 3, "DAMAGED", "ệ".repeat(200))).andExpect(status().isOk());
    }

    /** Tồn hai kho, hàng đang chuyển và hao hụt của một SKU cộng lại (FR-023). */
    private long everywhere(long sku) {
        return jdbc.queryForObject("""
                select (select coalesce(sum(quantity), 0) from stock where sku_id = ?)
                     + (select coalesce(sum(case t.status when 'IN_TRANSIT' then l.quantity
                                                          when 'RECEIVED' then l.quantity - l.received_quantity
                                                          else 0 end), 0)
                        from stock_transfer_line l join stock_transfer t on t.id = l.transfer_id
                        where l.sku_id = ?)
                """, Long.class, sku, sku);
    }

    @Test
    void goodsAreNeverCreatedNorForgotten() throws Exception {
        long sku = createSku();
        stockUp(sku, 30);
        JsonNode transfer = createTransfer(transfer(line(sku, 20)));
        assertThat(everywhere(sku)).isEqualTo(30);
        JsonNode shipped = read(ship(transfer).andExpect(status().isOk()));
        assertThat(everywhere(sku)).isEqualTo(30);
        receive(shipped, received(sku, 18, "MISSING", null)).andExpect(status().isOk());
        assertThat(everywhere(sku)).isEqualTo(30);
        assertThat(quantity(sku)).isEqualTo(10);
        assertThat(quantityAt(destination, sku)).isEqualTo(18);
    }
}
