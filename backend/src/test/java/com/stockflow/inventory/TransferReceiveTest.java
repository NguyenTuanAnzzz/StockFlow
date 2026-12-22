package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T031: kho đến xác nhận nhận đủ hàng (US2). Nhận thiếu ở TransferLossTest. */
class TransferReceiveTest extends TransferTestBase {

    private JsonNode shipped(long sku, int quantity) throws Exception {
        stockUp(sku, quantity);
        return createShipped(transfer(line(sku, quantity)));
    }

    private void assertStillInTransit(JsonNode transfer) throws Exception {
        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
    }

    private RequestPostProcessor asBoth() {
        long both = createStaff(warehouse);
        assignToWarehouse(destination, both);
        return asRole(both, "STAFF");
    }

    @Test
    void receivingAddsToTheDestinationOnly() throws Exception {
        long known = createSku();
        long fresh = createSku();
        stockUp(known, 10);
        stockUp(fresh, 10);
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, 1)", destination, known);
        JsonNode transfer = createShipped(transfer(line(known, 4), line(fresh, 3)));

        // Thứ tự gửi lên không cần giống thứ tự trên phiếu
        JsonNode received = read(receive(transfer, received(fresh, 3), received(known, 4)).andExpect(status().isOk()));

        assertThat(received.get("status").asText()).isEqualTo("RECEIVED");
        assertThat(received.at("/receivedBy/id").asLong()).isEqualTo(receiver);
        assertThat(received.get("receivedAt").isNull()).isFalse();
        assertThat(received.get("canReceive").asBoolean()).isFalse();
        assertThat(received.at("/lines/0/receivedQuantity").asInt()).isEqualTo(4);
        assertThat(received.at("/lines/0/lossQuantity").asInt()).isZero();
        assertThat(received.at("/lines/0/lossReason").isNull()).isTrue();
        assertThat(received.at("/lines/1/receivedQuantity").asInt()).isEqualTo(3);
        assertThat(quantityAt(destination, known)).isEqualTo(5);
        assertThat(quantityAt(destination, fresh)).isEqualTo(3);
        assertThat(quantity(known)).isEqualTo(6);
        assertThat(quantity(fresh)).isEqualTo(7);
        assertThat(ledgerCount(known)).isEqualTo(2);

        JsonNode entry = read(send(HttpMethod.GET, "/api/warehouses/" + destination + "/skus/" + fresh + "/ledger",
                null, asReceiver()).andExpect(status().isOk())).at("/entries/content/0");
        assertThat(entry.get("change").asInt()).isEqualTo(3);
        assertThat(entry.get("balanceAfter").asInt()).isEqualTo(3);
        assertThat(entry.at("/transfer/leg").asText()).isEqualTo("IN");
        assertThat(entry.at("/transfer/otherWarehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(entry.at("/confirmedBy/id").asLong()).isEqualTo(receiver);

        // Người của kho đi thấy cùng nội dung, và câu trả lời của lệnh nhận khớp với bản đã lưu
        assertThat(read(send(HttpMethod.GET, transferPath(transfer), null, asReceiver()))).isEqualTo(received);
        assertThat(reloadTransfer(transfer).get("lines")).isEqualTo(received.get("lines"));
    }

    static Stream<Object> badQuantities() {
        return Stream.of(-1, 1.5, 5, 10_000_000_000L);
    }

    @ParameterizedTest
    @MethodSource("badQuantities")
    void receivedQuantityMustBeAWholeNumberUpToTheShippedOne(Object quantity) throws Exception {
        long good = createSku();
        long bad = createSku();
        stockUp(good, 4);
        stockUp(bad, 4);
        JsonNode transfer = createShipped(transfer(line(good, 4), line(bad, 4)));

        receive(transfer, received(good, 4), received(bad, quantity)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].receivedQuantity"));

        assertStillInTransit(transfer);
        assertThat(quantityAt(destination, good)).isNull();
    }

    @Test
    void anEmptyQuantityIsNotReadAsZero() throws Exception {
        long sku = createSku();
        JsonNode transfer = shipped(sku, 4);
        receive(transfer, received(sku, null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].receivedQuantity"));
        assertStillInTransit(transfer);
    }

    @Test
    void everySkuOfTheTransferMustBeListedExactlyOnce() throws Exception {
        long a = createSku();
        long b = createSku();
        long stranger = createSku();
        stockUp(a, 4);
        stockUp(b, 4);
        JsonNode transfer = createShipped(transfer(line(a, 4), line(b, 4)));

        receive(transfer, received(a, 4)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString(skuCode(b))));
        receive(transfer).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines"));
        receive(transfer, received(a, 4), received(b, 4), received(stranger, 1)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[2].skuId"));
        receive(transfer, received(a, 4), received(b, 4), received(a, 4)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[2].skuId"));

        assertStillInTransit(transfer);
        assertThat(quantityAt(destination, a)).isNull();
    }

    @ParameterizedTest
    @CsvSource({"RECEIVED, true", "RETURNED, false", "CANCELLED, false"})
    void onlyATransferOnTheWayCanBeReceivedAndTheMessageNamesWho(String target, boolean byReceiver) throws Exception {
        long sku = createSku();
        stockUp(sku, 4);
        JsonNode transfer = createTransfer(transfer(line(sku, 4)));
        moveTo(transfer.get("id").asLong(), target);
        String name = jdbc.queryForObject("select full_name from app_user where id = ?", String.class,
                byReceiver ? receiver : staff);

        receive(transfer, asBoth(), received(sku, 4)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_IN_TRANSIT"))
                .andExpect(jsonPath("$.message", containsString(name)));
        assertThat(quantityAt(destination, sku)).isNull();
    }

    @Test
    void aDraftCannotBeReceived() throws Exception {
        long sku = createSku();
        stockUp(sku, 4);
        JsonNode transfer = createTransfer(transfer(line(sku, 4)));

        receive(transfer, asBoth(), received(sku, 4)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRANSFER_NOT_IN_TRANSIT"));
        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
    }

    /** Hàng đã ở trên đường thì phải nhận được, dù SKU hay sản phẩm vừa bị ngừng (FR-020). */
    @Test
    void goodsStoppedOnTheWayAreStillReceived() throws Exception {
        long stoppedSku = createSku();
        long stoppedProduct = createSku();
        stockUp(stoppedSku, 2);
        stockUp(stoppedProduct, 2);
        JsonNode transfer = createShipped(transfer(line(stoppedSku, 2), line(stoppedProduct, 2)));
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", stoppedSku);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)",
                stoppedProduct);

        receive(transfer, received(stoppedSku, 2), received(stoppedProduct, 2)).andExpect(status().isOk());

        assertThat(quantityAt(destination, stoppedSku)).isEqualTo(2);
        assertThat(quantityAt(destination, stoppedProduct)).isEqualTo(2);
    }

    @Test
    void openingStockIsRefusedForASkuThatArrivedByTransfer() throws Exception {
        long sku = createSku();
        receive(shipped(sku, 4), received(sku, 4)).andExpect(status().isOk());

        Map<String, Object> body = opening(line(sku, 9));
        body.put("warehouseId", destination);
        JsonNode document = read(send(HttpMethod.POST, DOCUMENTS, body, asReceiver()).andExpect(status().isCreated()));
        send(HttpMethod.POST, path(document) + "/confirm", Map.of("version", document.get("version").asLong()),
                asReceiver()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OPENING_NOT_FIRST"));
        assertThat(quantityAt(destination, sku)).isEqualTo(4);
    }

    @RepeatedTest(10)
    void twoPeopleReceivingAtOnceAddTheGoodsOnce() throws Exception {
        long sku = createSku();
        JsonNode transfer = shipped(sku, 4);
        RequestPostProcessor other = asBoth();

        List<Integer> statuses = together(
                () -> statusOf(receive(transfer, received(sku, 4))),
                () -> statusOf(receive(transfer, other, received(sku, 4))));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(quantityAt(destination, sku)).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from stock_ledger where warehouse_id = ? and sku_id = ?",
                Integer.class, destination, sku)).isEqualTo(1);
    }

    /** Dòng thẻ kho thứ hai bị database từ chối: số thực nhận và tồn đã ghi cũng phải trở lại như cũ (FR-022). */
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

        receive(transfer, received(a, 1), received(b, 1)).andExpect(status().isInternalServerError());

        assertStillInTransit(transfer);
        assertThat(quantityAt(destination, a)).isNull();
        assertThat(quantityAt(destination, b)).isNull();
    }
}
