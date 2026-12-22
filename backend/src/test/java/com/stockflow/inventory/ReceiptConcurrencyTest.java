package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.test.web.servlet.ResultActions;

/** T017: các thao tác cùng lúc trên phiếu nhập (US1). Lặp lại vì lỗi tranh chấp không phải lần nào cũng lộ ra. */
class ReceiptConcurrencyTest extends InventoryTestBase {

    private String codeOf(ResultActions result) throws Exception {
        return read(result).path("code").asText();
    }

    @RepeatedTest(10)
    void confirmingTwiceAtOnceCountsOnce() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt(line(sku, 5)));

        List<ResultActions> results = together(() -> confirm(document), () -> confirm(document));

        assertThat(results).extracting(InventoryTestBase::statusOf).containsExactlyInAnyOrder(200, 409);
        assertThat(codeOf(results.stream().filter(r -> statusOf(r) == 409).findFirst().orElseThrow()))
                .isEqualTo("DOCUMENT_NOT_DRAFT");
        assertThat(quantity(sku)).isEqualTo(5);
        assertThat(ledgerCount(sku)).isEqualTo(1);
    }

    @RepeatedTest(10)
    void onlyOneOpeningDocumentWinsForTheSameSku() throws Exception {
        long sku = createSku();
        JsonNode first = create(opening(line(sku, 5)));
        JsonNode second = create(opening(line(sku, 5)));

        List<ResultActions> results = together(() -> confirm(first), () -> confirm(second));

        assertThat(results).extracting(InventoryTestBase::statusOf).containsExactlyInAnyOrder(200, 409);
        assertThat(codeOf(results.stream().filter(r -> statusOf(r) == 409).findFirst().orElseThrow()))
                .isEqualTo("OPENING_NOT_FIRST");
        assertThat(quantity(sku)).isEqualTo(5);
    }

    @RepeatedTest(10)
    void sameSkusInOppositeOrderBothFinish() throws Exception {
        long a = createSku();
        long b = createSku();
        JsonNode first = create(receipt(line(a, 1), line(b, 2)));
        JsonNode second = create(receipt(line(b, 4), line(a, 8)));

        List<ResultActions> results = together(() -> confirm(first), () -> confirm(second));

        assertThat(results).extracting(InventoryTestBase::statusOf).containsExactly(200, 200);
        assertThat(quantity(a)).isEqualTo(9);
        assertThat(quantity(b)).isEqualTo(6);
        assertLedgerMatchesStock(a);
        assertLedgerMatchesStock(b);
    }

    @RepeatedTest(10)
    void confirmingWhileAColleagueSavesLetsOnlyOneThrough() throws Exception {
        long sku = createSku();
        JsonNode document = create(receipt(line(sku, 5)));

        List<ResultActions> results = together(() -> confirm(document),
                () -> update(document, patch(document, line(sku, 50))));

        assertThat(results).extracting(InventoryTestBase::statusOf).containsExactlyInAnyOrder(200, 409);
        if (statusOf(results.get(0)) == 200) {
            assertThat(quantity(sku)).isEqualTo(5);
        } else {
            assertThat(quantity(sku)).isNull();
            assertThat(reload(document).at("/lines/0/quantity").asInt()).isEqualTo(50);
        }
    }
}
