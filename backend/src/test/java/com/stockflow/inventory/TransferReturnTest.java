package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** T038: kho đi nhận lại toàn bộ hàng khi phiếu còn đang chuyển (US6). */
class TransferReturnTest extends TransferTestBase {

    /** Kho đi có 10 rồi chuyển 4, như kịch bản của US6. */
    private JsonNode shippedFourOfTen(long sku) throws Exception {
        stockUp(sku, 10);
        return createShipped(transfer(line(sku, 4)));
    }

    private int ledgerCountOf(long warehouseId, long sku) {
        return jdbc.queryForObject("select count(*) from stock_ledger where warehouse_id = ? and sku_id = ?",
                Integer.class, warehouseId, sku);
    }

    @Test
    void theGoodsGoBackToTheSource() throws Exception {
        long sku = createSku();
        JsonNode transfer = shippedFourOfTen(sku);
        assertThat(quantity(sku)).isEqualTo(6);

        JsonNode view = read(sendBack(transfer, "  Xe hỏng giữa đường ").andExpect(status().isOk()));

        assertThat(view.get("status").asText()).isEqualTo("RETURNED");
        assertThat(view.get("returnReason").asText()).isEqualTo("Xe hỏng giữa đường");
        assertThat(view.at("/returnedBy/id").asLong()).isEqualTo(staff);
        assertThat(view.get("returnedAt").isNull()).isFalse();
        assertThat(view.get("canReturn").asBoolean()).isFalse();
        assertThat(view.at("/lines/0/receivedQuantity").isNull()).isTrue();
        assertThat(reloadTransfer(transfer)).isEqualTo(view);

        assertThat(quantity(sku)).isEqualTo(10);
        assertThat(quantityAt(destination, sku)).isNull();
        assertThat(ledgerCountOf(destination, sku)).isZero();
        assertThat(jdbc.queryForList(
                "select change from stock_ledger where warehouse_id = ? and sku_id = ? order by id", Long.class,
                warehouse, sku)).containsExactly(10L, -4L, 4L);
        Map<String, Object> last = jdbc.queryForMap("""
                select transfer_leg, balance_after, confirmed_by from stock_ledger
                where warehouse_id = ? and sku_id = ? order by id desc limit 1
                """, warehouse, sku);
        assertThat(last).containsEntry("transfer_leg", "RETURN").containsEntry("confirmed_by", staff);
        assertThat(((Number) last.get("balance_after")).longValue()).isEqualTo(10);
        assertLedgerMatchesStock(sku);
    }

    @Test
    void everyLineGoesBackInFull() throws Exception {
        long a = createSku();
        long b = createSku();
        stockUp(a, 5);
        stockUp(b, 7);
        JsonNode transfer = createShipped(transfer(line(b, 7), line(a, 2)));

        sendBack(transfer, "Sai kho đến").andExpect(status().isOk());

        assertThat(quantity(a)).isEqualTo(5);
        assertThat(quantity(b)).isEqualTo(7);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void aReasonIsRequired(String reason) throws Exception {
        long sku = createSku();
        JsonNode transfer = shippedFourOfTen(sku);

        sendBack(transfer, reason).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));

        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
        assertThat(quantity(sku)).isEqualTo(6);
    }

    @Test
    void theReasonHoldsUpToFiveHundredCharacters() throws Exception {
        JsonNode transfer = shippedFourOfTen(createSku());
        sendBack(transfer, "ệ".repeat(501)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
        sendBack(transfer, "ệ".repeat(500)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource({"DRAFT, chưa được xác nhận xuất", "RECEIVED, xác nhận nhận lúc", "RETURNED, nhận lại về kho đi lúc",
            "CANCELLED, hủy lúc"})
    void onlyGoodsOnTheRoadCanGoBack(String state, String message) throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode transfer = createTransfer(transfer(line(sku, 4)));
        moveTo(transfer.get("id").asLong(), state);
        JsonNode before = reloadTransfer(transfer);

        sendBack(transfer, "Xe hỏng").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_IN_TRANSIT"))
                .andExpect(jsonPath("$.message").value(containsString(message)));

        assertThat(reloadTransfer(transfer)).isEqualTo(before);
        assertThat(quantity(sku)).isEqualTo(10);
    }

    /** Hàng đã rời kho rồi, nên ngừng SKU giữa đường không được làm hàng kẹt lại (FR-021c). */
    @Test
    void goodsStoppedOnTheWayStillGoBack() throws Exception {
        long sku = createSku();
        JsonNode transfer = shippedFourOfTen(sku);
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", sku);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)", sku);

        sendBack(transfer, "Ngừng bán").andExpect(status().isOk());
        assertThat(quantity(sku)).isEqualTo(10);
    }

    @RepeatedTest(10)
    void receivingAndSendingBackAtOnceLetExactlyOneWin() throws Exception {
        long sku = createSku();
        JsonNode transfer = shippedFourOfTen(sku);

        List<Integer> statuses = together(
                () -> statusOf(receive(transfer, received(sku, 4))),
                () -> statusOf(sendBack(transfer, "Xe hỏng")));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        boolean received = statuses.get(0) == 200;
        assertThat(reloadTransfer(transfer).get("status").asText()).isEqualTo(received ? "RECEIVED" : "RETURNED");
        assertThat(quantity(sku)).isEqualTo(received ? 6 : 10);
        assertThat(quantityAt(destination, sku)).isEqualTo(received ? 4L : null);
    }

    @RepeatedTest(10)
    void sendingBackTwiceAtOnceAddsTheGoodsOnce() throws Exception {
        long sku = createSku();
        JsonNode transfer = shippedFourOfTen(sku);

        List<Integer> statuses = together(
                () -> statusOf(sendBack(transfer, "Xe hỏng")),
                () -> statusOf(sendBack(transfer, "Xe hỏng")));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(quantity(sku)).isEqualTo(10);
        assertThat(ledgerCount(sku)).isEqualTo(3);
    }

    /** Dòng thẻ kho thứ hai bị database từ chối: tồn của dòng đầu cũng phải trở lại như cũ (FR-022). */
    @Test
    void aFailureHalfwayChangesNothing() throws Exception {
        long a = createSku();
        long b = createSku();
        stockUp(a, 5);
        stockUp(b, 5);
        JsonNode transfer = createShipped(transfer(line(a, 1), line(b, 1)));
        long secondLine = jdbc.queryForObject(
                "select id from stock_transfer_line where transfer_id = ? and sku_id = ?", Long.class,
                transfer.get("id").asLong(), b);
        jdbc.update("""
                insert into stock_ledger (warehouse_id, sku_id, transfer_line_id, transfer_leg, change, balance_after,
                        confirmed_by, confirmed_at)
                values (?, ?, ?, 'IN', 1, 5, ?, now())
                """, warehouse, b, secondLine, staff);

        sendBack(transfer, "Xe hỏng").andExpect(status().isInternalServerError());

        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
        assertThat(quantity(a)).isEqualTo(4);
        assertThat(quantity(b)).isEqualTo(4);
    }
}
