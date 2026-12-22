package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;

/** T013: lập phiếu chuyển nháp và chọn kho đến (US1). */
class TransferCreateTest extends TransferTestBase {

    private static final long MISSING = 999_999_999L;

    private static LocalDate todayInVietnam() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private void rejected(Map<String, Object> body, String field) throws Exception {
        postTransfer(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
    }

    @Test
    void createsADraftWithoutTouchingStock() throws Exception {
        long inStock = createSku();
        long never = createSku();
        stockUp(inStock, 10);
        Map<String, Object> body = transfer(line(never, 2), line(inStock, 4));
        body.put("note", "  Hàng cho cuối tuần  ");

        JsonNode transfer = createTransfer(body);

        assertThat(transfer.get("code").asText()).matches("CK-\\d{6,}");
        assertThat(transfer.get("status").asText()).isEqualTo("DRAFT");
        assertThat(transfer.at("/fromWarehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(transfer.at("/toWarehouse/id").asLong()).isEqualTo(destination);
        assertThat(transfer.get("note").asText()).isEqualTo("Hàng cho cuối tuần");
        assertThat(transfer.at("/createdBy/id").asLong()).isEqualTo(staff);
        assertThat(transfer.get("shippedBy").isNull()).isTrue();
        assertThat(transfer.get("lines").findValuesAsText("skuId"))
                .containsExactly(String.valueOf(never), String.valueOf(inStock));
        // tồn ở kho đi, để người lập biết còn bao nhiêu mà chuyển (FR-016)
        assertThat(transfer.get("lines").findValuesAsText("stockQuantity")).containsExactly("0", "10");
        assertThat(transfer.at("/lines/0/receivedQuantity").isNull()).isTrue();
        assertThat(transfer.at("/lines/0/lossQuantity").isNull()).isTrue();
        assertThat(quantity(inStock)).isEqualTo(10);
        assertThat(quantityAt(destination, inStock)).isNull();
        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
    }

    @Test
    void aDraftMayHaveNoLinesAndDefaultsToToday() throws Exception {
        JsonNode first = createTransfer(transfer());
        assertThat(first.get("lines").size()).isZero();
        assertThat(first.get("documentDate").asText()).isEqualTo(todayInVietnam().toString());
        assertThat(createTransfer(transfer()).get("code")).isNotEqualTo(first.get("code"));
    }

    @Test
    void destinationMustExistAndDifferFromTheSource() throws Exception {
        rejected(transferBetween(warehouse, warehouse), "toWarehouseId");
        rejected(transferBetween(warehouse, MISSING), "toWarehouseId");
        Map<String, Object> body = transfer();
        body.remove("toWarehouseId");
        rejected(body, "toWarehouseId");
        body = transfer();
        body.remove("fromWarehouseId");
        rejected(body, "fromWarehouseId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.5", "1000001"})
    void quantityMustBeAWholeNumberInRange(String quantity) throws Exception {
        rejected(transfer(line(createSku(), 1), line(createSku(), json.readTree(quantity))), "lines[1].quantity");
    }

    @Test
    void repeatedOrUnknownSkuIsReportedOnItsLine() throws Exception {
        long sku = createSku();
        rejected(transfer(line(sku, 1), line(sku, 2)), "lines[1].skuId");
        rejected(transfer(line(sku, 1), line(MISSING, 2)), "lines[1].skuId");
    }

    @Test
    void tooManyLinesFutureDatesAndLongNotesAreRejected() throws Exception {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            lines.add(line(i + 1, 1));
        }
        Map<String, Object> many = transfer();
        many.put("lines", lines);
        rejected(many, "lines");

        Map<String, Object> tomorrow = transfer();
        tomorrow.put("documentDate", todayInVietnam().plusDays(1).toString());
        rejected(tomorrow, "documentDate");

        Map<String, Object> longNote = transfer();
        longNote.put("note", "x".repeat(501));
        rejected(longNote, "note");
    }

    @Test
    void closedDestinationIsRefusedOnItsField() throws Exception {
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", destination);
        postTransfer(transfer()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("toWarehouseId"));
    }

    @Test
    void closedSourceIsForbidden() throws Exception {
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", warehouse);
        postTransfer(transfer()).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void stoppedCatalogItemsAreRefusedAndEveryLineIsListed() throws Exception {
        long good = createSku();
        long stoppedSku = createSku();
        long stoppedProduct = createSku();
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", stoppedSku);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)",
                stoppedProduct);

        postTransfer(transfer(line(good, 1), line(stoppedSku, 1), line(stoppedProduct, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATALOG_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors.length()").value(2))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[1].skuId"))
                .andExpect(jsonPath("$.fieldErrors[1].field").value("lines[2].skuId"));
    }

    @Test
    void destinationsAreAllActiveWarehousesWithOnlyCodeAndName() throws Exception {
        long closed = createWarehouse("INV");
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", closed);

        JsonNode list = read(send(HttpMethod.GET, TRANSFERS + "/destinations", null, asStaff())
                .andExpect(status().isOk()));

        assertThat(list.findValuesAsText("id")).contains(String.valueOf(destination), String.valueOf(warehouse))
                .doesNotContain(String.valueOf(closed));
        assertThat(list.findValuesAsText("code")).isSorted();
        List<String> fields = new ArrayList<>();
        list.get(0).fieldNames().forEachRemaining(fields::add);
        assertThat(fields).containsExactlyInAnyOrder("id", "code", "name");
    }

    @Test
    void listShowsNewestFirstWithLineCounts() throws Exception {
        JsonNode older = createTransfer(transfer(line(createSku(), 1), line(createSku(), 1)));
        JsonNode newer = createTransfer(transfer());

        JsonNode page = read(send(HttpMethod.GET, TRANSFERS + "?size=1", null, asStaff()).andExpect(status().isOk()));
        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        assertThat(page.at("/content/0/id")).isEqualTo(newer.get("id"));
        assertThat(page.at("/content/0/lineCount").asInt()).isZero();
        assertThat(page.at("/content/0/lossTotal").asInt()).isZero();

        JsonNode second = read(send(HttpMethod.GET, TRANSFERS + "?size=1&page=1", null, asStaff())).at("/content/0");
        assertThat(second.get("id")).isEqualTo(older.get("id"));
        assertThat(second.get("lineCount").asInt()).isEqualTo(2);
        assertThat(second.at("/fromWarehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(second.at("/toWarehouse/id").asLong()).isEqualTo(destination);
        assertThat(second.at("/createdBy/id").asLong()).isEqualTo(staff);
        assertThat(second.get("shippedAt").isNull()).isTrue();
    }
}
