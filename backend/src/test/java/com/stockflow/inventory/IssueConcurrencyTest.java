package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** T038: nhiều người xuất cùng lúc, tồn kho không bao giờ âm và không trừ hai lần (US2, SC-002, FR-021, FR-022). */
class IssueConcurrencyTest extends InventoryTestBase {

    private Callable<Integer> confirming(JsonNode document) {
        return () -> statusOf(confirm(document));
    }

    private Callable<JsonNode> creating(long sku) {
        return () -> create(issue(line(sku, 1)));
    }

    @Test
    void onlyOneOfTwoIssuesGetsTheLastPiece() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 1)));
        JsonNode a = create(issue(line(sku, 1)));
        JsonNode b = create(issue(line(sku, 1)));

        assertThat(together(confirming(a), confirming(b))).containsExactlyInAnyOrder(200, 409);

        assertThat(quantity(sku)).isZero();
        assertThat(ledgerCount(sku)).isEqualTo(2);
        assertThat(List.of(reload(a).get("status").asText(), reload(b).get("status").asText()))
                .containsExactlyInAnyOrder("CONFIRMED", "DRAFT");
    }

    @Test
    @SuppressWarnings("unchecked")
    void fiftyIssuesForTenPiecesAlwaysEndWithExactlyTen() throws Exception {
        for (int round = 0; round < 20; round++) {
            long sku = createSku();
            createConfirmed(receipt(line(sku, 10)));
            List<JsonNode> drafts = together(IntStream.range(0, 50).mapToObj(i -> creating(sku))
                    .toArray(Callable[]::new));

            List<Integer> statuses = together(drafts.stream().map(this::confirming).toArray(Callable[]::new));

            assertThat(statuses).as("round %d", round).containsOnly(200, 409);
            assertThat(statuses.stream().filter(s -> s == 200)).as("round %d", round).hasSize(10);
            assertThat(quantity(sku)).isZero();
            assertThat(ledgerCount(sku)).isEqualTo(11);
            assertLedgerMatchesStock(sku);
        }
    }

    @Test
    void confirmingTheSameIssueTwiceTakesStockOnce() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 10)));
        JsonNode document = create(issue(line(sku, 3)));

        assertThat(together(confirming(document), confirming(document))).containsExactlyInAnyOrder(200, 409);

        assertThat(quantity(sku)).isEqualTo(7);
        assertThat(ledgerCount(sku)).isEqualTo(2);
    }

    @Test
    void receiptsAndIssuesOfTheSameSkusKeepTheLedgerInStep() throws Exception {
        long a = createSku();
        long b = createSku();
        createConfirmed(receipt(line(a, 100), line(b, 100)));
        // thứ tự dòng ngược nhau: khóa theo sku_id nên không khóa chéo
        JsonNode in1 = create(receipt(line(a, 5), line(b, 5)));
        JsonNode in2 = create(receipt(line(b, 7), line(a, 7)));
        JsonNode out1 = create(issue(line(b, 20), line(a, 20)));
        JsonNode out2 = create(issue(line(a, 30), line(b, 30)));

        assertThat(together(confirming(in1), confirming(out1), confirming(in2), confirming(out2))).containsOnly(200);

        assertThat(quantity(a)).isEqualTo(62);
        assertThat(quantity(b)).isEqualTo(62);
        assertLedgerMatchesStock(a);
        assertLedgerMatchesStock(b);
    }
}
