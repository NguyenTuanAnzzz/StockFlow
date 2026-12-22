package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** T052 (SC-007): xuất, nhận và nhận lại phiếu 200 dòng, mức tối đa của một phiếu, mỗi lần dưới 2 giây. */
class LargeTransferTest extends TransferTestBase {

    private static final int LINES = 200;
    private static final Duration LIMIT = Duration.ofSeconds(2);

    private final List<Long> skus = new ArrayList<>();

    @BeforeEach
    void stockTwoHundredSkus() throws Exception {
        for (int i = 0; i < LINES; i++) {
            skus.add(createSku());
        }
        createConfirmed(receipt(lines(5)));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object>[] lines(int quantity) {
        return skus.stream().map(sku -> line(sku, quantity)).toArray(Map[]::new);
    }

    private JsonNode inTime(String step, Callable<ResultActions> action) throws Exception {
        long start = System.nanoTime();
        JsonNode result = read(action.call().andExpect(status().isOk()));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).as(step).isLessThan(LIMIT);
        assertThat(result.get("lines")).hasSize(LINES);
        return result;
    }

    /** Mọi dòng đều thiếu, để phần ghi hao hụt cũng ở mức nặng nhất. */
    @Test
    @SuppressWarnings("unchecked")
    void shippingAndReceivingStayUnderTwoSeconds() throws Exception {
        JsonNode draft = createTransfer(transfer(lines(3)));
        JsonNode shipped = inTime("xuất", () -> ship(draft));

        Map<String, Object>[] received = skus.stream().map(sku -> {
            Map<String, Object> line = received(sku, 2);
            line.put("lossReason", "DAMAGED");
            return line;
        }).toArray(Map[]::new);
        inTime("nhận", () -> receive(shipped, received));

        assertThat(skus).allSatisfy(sku -> {
            assertThat(quantityAt(warehouse, sku)).isEqualTo(2);
            assertThat(quantityAt(destination, sku)).isEqualTo(2);
            assertLedgerMatchesStock(sku);
        });
    }

    @Test
    void sendingBackStaysUnderTwoSeconds() throws Exception {
        JsonNode shipped = createShipped(transfer(lines(3)));
        inTime("nhận lại", () -> sendBack(shipped, "Xe hỏng"));
        assertThat(skus).allSatisfy(sku -> {
            assertThat(quantityAt(warehouse, sku)).isEqualTo(5);
            assertLedgerMatchesStock(sku);
        });
    }
}
