package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;

/** T015: nhiều người xuất cùng lúc (US1, SC-004, FR-022). */
class TransferShipConcurrencyTest extends TransferTestBase {

    private Callable<Integer> shipping(JsonNode transfer) {
        return () -> statusOf(ship(transfer));
    }

    @Test
    void shippingTheSameTransferTwiceTakesStockOnce() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode transfer = createTransfer(transfer(line(sku, 3)));

        assertThat(together(shipping(transfer), shipping(transfer))).containsExactlyInAnyOrder(200, 409);

        assertThat(quantity(sku)).isEqualTo(7);
        assertThat(ledgerCount(sku)).isEqualTo(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void fiftyIssuesAndTransfersForTenPiecesAlwaysEndWithExactlyTen() throws Exception {
        for (int round = 0; round < 20; round++) {
            long sku = createSku();
            stockUp(sku, 10);
            List<Callable<Integer>> confirmations = new ArrayList<>();
            for (int i = 0; i < 25; i++) {
                JsonNode issue = create(issue(line(sku, 1)));
                confirmations.add(() -> statusOf(confirm(issue)));
                confirmations.add(shipping(createTransfer(transfer(line(sku, 1)))));
            }

            List<Integer> statuses = together(confirmations.toArray(Callable[]::new));

            assertThat(statuses).as("round %d", round).containsOnly(200, 409);
            assertThat(statuses.stream().filter(s -> s == 200)).as("round %d", round).hasSize(10);
            assertThat(quantity(sku)).isZero();
            assertThat(ledgerCount(sku)).isEqualTo(11);
            assertLedgerMatchesStock(sku);
        }
    }

    @Test
    void oppositeTransfersOfTheSameSkusNeverDeadlock() throws Exception {
        long a = createSku();
        long b = createSku();
        stockUp(a, 100);
        stockUp(b, 100);
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, 100), (?, ?, 100)",
                destination, a, destination, b);

        for (int round = 0; round < 20; round++) {
            JsonNode there = createTransfer(transfer(line(a, 1), line(b, 1)));
            JsonNode back = read(send(HttpMethod.POST, TRANSFERS,
                    transferBetween(destination, warehouse, line(b, 1), line(a, 1)), asReceiver()));
            assertThat(together(shipping(there), () -> statusOf(ship(back, asReceiver()))))
                    .as("round %d", round).containsOnly(200);
        }

        for (long sku : new long[] {a, b}) {
            assertThat(quantity(sku)).isEqualTo(80);
            assertThat(quantityAt(destination, sku)).isEqualTo(80);
        }
    }

    @RepeatedTest(15)
    void goodsAreNeverOnTheWayToAClosedWarehouse() throws Exception {
        long sku = createSku();
        stockUp(sku, 5);
        JsonNode transfer = createTransfer(transfer(line(sku, 5)));

        List<Integer> statuses = together(shipping(transfer), () -> statusOf(send(HttpMethod.POST,
                "/api/admin/warehouses/" + destination + "/deactivate", null, asAdmin())));

        assertThat(statuses).isIn(List.of(200, 409), List.of(409, 200));
        String warehouseStatus = jdbc.queryForObject("select status from warehouse where id = ?", String.class,
                destination);
        assertThat(reloadTransfer(transfer).get("status").asText())
                .isEqualTo(warehouseStatus.equals("ACTIVE") ? "IN_TRANSIT" : "DRAFT");
    }
}
