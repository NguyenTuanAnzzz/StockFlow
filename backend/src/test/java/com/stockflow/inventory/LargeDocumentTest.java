package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** T058 (SC-007): xác nhận phiếu 200 dòng, mức tối đa của một phiếu, trong dưới 2 giây. */
class LargeDocumentTest extends InventoryTestBase {

    private static final int LINES = 200;
    private static final Duration LIMIT = Duration.ofSeconds(2);

    @Test
    void confirmingTwoHundredLinesStaysUnderTwoSeconds() throws Exception {
        List<Long> skus = new ArrayList<>();
        for (int i = 0; i < LINES; i++) {
            skus.add(createSku());
        }

        confirmInTime(withLines(receipt(), skus, 5));
        assertThat(skus).allSatisfy(sku -> assertThat(quantity(sku)).isEqualTo(5));

        confirmInTime(withLines(issue(), skus, 3));
        assertThat(skus).allSatisfy(sku -> {
            assertThat(quantity(sku)).isEqualTo(2);
            assertLedgerMatchesStock(sku);
        });
    }

    private void confirmInTime(Map<String, Object> body) throws Exception {
        JsonNode draft = create(body);
        long start = System.nanoTime();
        JsonNode confirmed = read(confirm(draft).andExpect(status().isOk()));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as(body.get("kind").toString()).isLessThan(LIMIT);
        assertThat(confirmed.get("lines")).hasSize(LINES);
    }

    private static Map<String, Object> withLines(Map<String, Object> body, List<Long> skus, int quantity) {
        body.put("lines", skus.stream().map(sku -> line(sku, quantity)).toList());
        return body;
    }
}
