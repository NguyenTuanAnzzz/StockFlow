package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockflow.inventory.domain.TransferLeg;
import com.stockflow.inventory.service.StockPostingService;
import com.stockflow.inventory.service.StockPostingService.Movement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

/** T018: thẻ kho trộn phiếu nhập, xuất với phiếu chuyển (FR-025, research R10). */
class TransferLedgerTest extends TransferTestBase {

    @Autowired
    StockPostingService posting;

    private JsonNode ledger(long warehouseId, long sku, String query) throws Exception {
        return read(send(HttpMethod.GET, "/api/warehouses/" + warehouseId + "/skus/" + sku + "/ledger" + query, null,
                asAdmin()).andExpect(status().isOk()));
    }

    /** Ghi thẳng qua cửa ghi tồn kho, để không phụ thuộc thao tác nhận và nhận lại của story sau. */
    private void post(long warehouseId, JsonNode transfer, long sku, int change, TransferLeg leg) {
        long line = jdbc.queryForObject("select id from stock_transfer_line where transfer_id = ? and sku_id = ?",
                Long.class, transfer.get("id").asLong(), sku);
        transactions.executeWithoutResult(tx -> posting.post(posting.lock(warehouseId, List.of(sku), true),
                List.of(new Movement(line, sku, change)), staff, leg));
    }

    @Test
    void transferRowsNameTheTransferAndTheOtherWarehouse() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode shipped = createShipped(transfer(line(sku, 4)));
        createConfirmed(issue(line(sku, 1)));

        JsonNode view = ledger(warehouse, sku, "");

        assertThat(view.get("currentQuantity").asInt()).isEqualTo(5);
        assertThat(view.get("openingBalance").asInt()).isZero();
        assertThat(view.get("closingBalance").asInt()).isEqualTo(5);
        assertThat(view.at("/entries/totalElements").asInt()).isEqualTo(3);
        JsonNode receipt = view.at("/entries/content/0");
        assertThat(receipt.get("transfer").isNull()).isTrue();
        assertThat(receipt.at("/document/kind").asText()).isEqualTo("RECEIPT");
        assertThat(receipt.get("reason").asText()).isEqualTo("SUPPLIER");

        JsonNode out = view.at("/entries/content/1");
        assertThat(out.get("change").asInt()).isEqualTo(-4);
        assertThat(out.get("balanceAfter").asInt()).isEqualTo(6);
        assertThat(out.get("document").isNull()).isTrue();
        assertThat(out.get("reason").isNull()).isTrue();
        assertThat(out.at("/transfer/id")).isEqualTo(shipped.get("id"));
        assertThat(out.at("/transfer/code")).isEqualTo(shipped.get("code"));
        assertThat(out.at("/transfer/leg").asText()).isEqualTo("OUT");
        assertThat(out.at("/transfer/otherWarehouse")).isEqualTo(shipped.get("toWarehouse"));
        assertThat(out.at("/confirmedBy/id").asLong()).isEqualTo(staff);

        JsonNode lastPage = ledger(warehouse, sku, "?size=2&page=1");
        assertThat(lastPage.at("/entries/totalElements").asInt()).isEqualTo(3);
        assertThat(lastPage.at("/entries/content").size()).isEqualTo(1);
        assertThat(lastPage.at("/entries/content/0/document/kind").asText()).isEqualTo("ISSUE");
    }

    @Test
    void arrivingAndReturningPointToTheOtherEnd() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode arrived = createShipped(transfer(line(sku, 4)));
        JsonNode returned = createShipped(transfer(line(sku, 3)));
        post(destination, arrived, sku, 4, TransferLeg.IN);
        post(warehouse, returned, sku, 3, TransferLeg.RETURN);

        JsonNode in = ledger(destination, sku, "").at("/entries/content/0/transfer");
        assertThat(in.get("leg").asText()).isEqualTo("IN");
        assertThat(in.get("otherWarehouse")).isEqualTo(arrived.get("fromWarehouse"));

        JsonNode back = ledger(warehouse, sku, "").at("/entries/content/3/transfer");
        assertThat(back.get("leg").asText()).isEqualTo("RETURN");
        assertThat(back.get("code")).isEqualTo(returned.get("code"));
        assertThat(back.get("otherWarehouse")).isEqualTo(returned.get("toWarehouse"));
    }
}
