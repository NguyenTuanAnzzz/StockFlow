package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T046: lọc, tìm và chia trang danh sách phiếu chuyển, và các kho cho bộ lọc (US4, FR-009, FR-027, FR-028). */
class TransferListTest extends TransferTestBase {

    private long third;
    private String draft;
    private String cancelled;
    private String inTransit;
    private String lossy;
    private String toThird;
    private String fromThird;

    /**
     * Sáu phiếu, tạo lần lượt giữa ba kho. staff thuộc kho đi và kho thứ ba, receiver chỉ thuộc kho đến:
     * nháp, đã hủy, đang chuyển, đã nhận thiếu (kho đi tới kho đến); đã nhận đủ (kho đi tới kho thứ ba);
     * đã trả về (kho thứ ba tới kho đến).
     */
    @BeforeEach
    void transfers() throws Exception {
        third = createWarehouse("INV");
        assignToWarehouse(third, staff);
        long sku = createSku();
        long other = createSku();
        stockUp(sku, 20);
        stockUp(other, 20);

        draft = code(createTransfer(dated(transfer(line(sku, 1)), "2026-03-01")));

        JsonNode toCancel = createTransfer(dated(transfer(line(sku, 1)), "2026-03-02"));
        moveTo(toCancel.get("id").asLong(), "CANCELLED");
        cancelled = code(toCancel);

        inTransit = code(createShipped(dated(transfer(line(sku, 2)), "2026-03-05")));

        JsonNode short1 = createShipped(dated(transfer(line(sku, 5), line(other, 4)), "2026-03-05"));
        receive(short1, withLoss(sku, 2), withLoss(other, 3)).andExpect(status().isOk());
        lossy = code(short1);

        JsonNode full = createTransfer(dated(transferBetween(warehouse, third, line(sku, 1)), "2026-03-08"));
        moveTo(full.get("id").asLong(), "RECEIVED");
        toThird = code(full);

        JsonNode back = createTransfer(dated(transferBetween(third, destination, line(sku, 1)), "2026-03-10"));
        moveTo(back.get("id").asLong(), "RETURNED");
        fromThird = code(back);
    }

    private static Map<String, Object> dated(Map<String, Object> body, String date) {
        body.put("documentDate", date);
        return body;
    }

    private static Map<String, Object> withLoss(long sku, int quantity) {
        Map<String, Object> line = received(sku, quantity);
        line.put("lossReason", "MISSING");
        return line;
    }

    private static String code(JsonNode transfer) {
        return transfer.get("code").asText();
    }

    /** params: tên và giá trị xen kẽ. */
    private ResultActions list(RequestPostProcessor who, Object... params) throws Exception {
        MockHttpServletRequestBuilder request = get(TRANSFERS).with(who);
        for (int i = 0; i < params.length; i += 2) {
            request.param((String) params[i], String.valueOf(params[i + 1]));
        }
        return mockMvc.perform(request);
    }

    private List<String> foundBy(RequestPostProcessor who, Object... params) throws Exception {
        List<String> codes = new ArrayList<>();
        read(list(who, params).andExpect(status().isOk())).get("content").forEach(t -> codes.add(code(t)));
        return codes;
    }

    private List<String> found(Object... params) throws Exception {
        return foundBy(asStaff(), params);
    }

    private List<Long> filterWarehouses(RequestPostProcessor who) throws Exception {
        List<Long> ids = new ArrayList<>();
        read(send(HttpMethod.GET, TRANSFERS + "/warehouses", null, who).andExpect(status().isOk()))
                .forEach(w -> ids.add(w.get("id").asLong()));
        return ids;
    }

    /** staff thuộc cả hai đầu của phiếu tới kho thứ ba, phiếu đó vẫn chỉ hiện một lần. */
    @Test
    void newestFirstWithoutFiltersAndWithoutRepeats() throws Exception {
        assertThat(found()).containsExactly(fromThird, toThird, lossy, inTransit, cancelled, draft);
    }

    @Test
    void eachFilterWorksAlone() throws Exception {
        assertThat(found("fromWarehouseId", third)).containsExactly(fromThird);
        assertThat(found("toWarehouseId", third)).containsExactly(toThird);
        assertThat(found("status", "IN_TRANSIT")).containsExactly(inTransit);
        assertThat(found("status", "CANCELLED")).containsExactly(cancelled);
        assertThat(found("hasLoss", "true")).containsExactly(lossy);
        assertThat(found("hasLoss", "")).hasSize(6);
    }

    @Test
    void theDateRangeUsesTheDocumentDateAndIncludesBothEnds() throws Exception {
        assertThat(found("from", "2026-03-05")).containsExactly(fromThird, toThird, lossy, inTransit);
        assertThat(found("to", "2026-03-05")).containsExactly(lossy, inTransit, cancelled, draft);
        assertThat(found("from", "2026-03-05", "to", "2026-03-05")).containsExactly(lossy, inTransit);
        assertThat(found("from", "2026-03-06", "to", "2026-03-07")).isEmpty();
        assertThat(found("from", "-999999999-01-01", "to", "+999999999-12-31")).hasSize(6);
    }

    @Test
    void searchMatchesPartOfTheNumberIgnoringCase() throws Exception {
        assertThat(found("q", "  " + lossy.toLowerCase() + " ")).containsExactly(lossy);
        assertThat(found("q", lossy.substring(3))).containsExactly(lossy);
        assertThat(found("q", " ")).hasSize(6);
        for (String notAWildcard : List.of("%", "_", "\\", "CK%")) {
            assertThat(found("q", notAWildcard)).isEmpty();
        }
    }

    @Test
    void filtersCombine() throws Exception {
        assertThat(found("fromWarehouseId", warehouse, "toWarehouseId", destination, "from", "2026-03-02"))
                .containsExactly(lossy, inTransit, cancelled);
        assertThat(found("status", "RECEIVED", "toWarehouseId", destination)).containsExactly(lossy);
        assertThat(found("hasLoss", "true", "toWarehouseId", third)).isEmpty();
        assertThat(found("q", draft, "status", "IN_TRANSIT")).isEmpty();
    }

    @Test
    void pagesDoNotOverlapAndKeepTheFilter() throws Exception {
        JsonNode first = read(list(asStaff(), "toWarehouseId", destination, "size", 2).andExpect(status().isOk()));
        assertThat(first.get("totalElements").asInt()).isEqualTo(5);
        assertThat(first.get("totalPages").asInt()).isEqualTo(3);
        assertThat(found("toWarehouseId", destination, "size", 2)).containsExactly(fromThird, lossy);
        assertThat(found("toWarehouseId", destination, "size", 2, "page", 1)).containsExactly(inTransit, cancelled);
        assertThat(found("toWarehouseId", destination, "size", 2, "page", 2)).containsExactly(draft);
        assertThat(found("toWarehouseId", destination, "size", 2, "page", 3)).isEmpty();
    }

    /** Tổng hao hụt cộng mọi dòng: thiếu 3 ở dòng đầu, thiếu 1 ở dòng sau. */
    @Test
    void theSummaryShowsWhenItLeftAndHowMuchWasLost() throws Exception {
        JsonNode received = read(list(asStaff(), "q", lossy)).at("/content/0");
        assertThat(received.get("lossTotal").asInt()).isEqualTo(4);
        assertThat(received.get("lineCount").asInt()).isEqualTo(2);
        assertThat(received.get("shippedAt").isNull()).isFalse();
        assertThat(received.get("receivedAt").isNull()).isFalse();

        JsonNode onTheWay = read(list(asStaff(), "q", inTransit)).at("/content/0");
        assertThat(onTheWay.get("lossTotal").asInt()).isZero();
        assertThat(onTheWay.get("shippedAt").isNull()).isFalse();
        assertThat(onTheWay.get("receivedAt").isNull()).isTrue();

        assertThat(read(list(asStaff(), "q", draft)).at("/content/0/shippedAt").isNull()).isTrue();
        assertThat(read(list(asStaff(), "q", toThird)).at("/content/0/lossTotal").asInt()).isZero();
    }

    @Test
    void theDestinationSeesATransferOnlyAfterItLeft() throws Exception {
        assertThat(foundBy(asReceiver())).containsExactly(fromThird, lossy, inTransit);
        assertThat(foundBy(asReceiver(), "status", "DRAFT")).isEmpty();
        assertThat(foundBy(asReceiver(), "status", "CANCELLED")).isEmpty();
        assertThat(foundBy(asReceiver(), "q", draft)).isEmpty();
        assertThat(foundBy(asRole(createManager(destination), "MANAGER"))).containsExactly(fromThird, lossy, inTransit);
    }

    /** Người của kho đến cần lọc "đi từ" một kho mình không thuộc; kết quả vẫn chỉ gồm phiếu được xem (research R6). */
    @Test
    void filteringByAWarehouseOutsideMyScopeIsNotAnError() throws Exception {
        long unrelated = createWarehouse("INV");
        assertThat(foundBy(asReceiver(), "fromWarehouseId", warehouse)).containsExactly(lossy, inTransit);
        assertThat(foundBy(asReceiver(), "toWarehouseId", third)).isEmpty();
        assertThat(foundBy(asReceiver(), "fromWarehouseId", unrelated)).isEmpty();
        assertThat(foundBy(asReceiver(), "fromWarehouseId", Long.MAX_VALUE)).isEmpty();
        assertThat(foundBy(asAdmin(), "toWarehouseId", Long.MAX_VALUE)).isEmpty();
        assertThat(foundBy(asAdmin(), "fromWarehouseId", warehouse, "status", "DRAFT")).containsExactly(draft);
    }

    @Test
    void someoneWithoutAWarehouseSeesNothing() throws Exception {
        RequestPostProcessor nobody = asRole(createUser(uniqueEmail("inv-none"), DEFAULT_PASSWORD, "STAFF"), "STAFF");
        assertThat(foundBy(nobody)).isEmpty();
        assertThat(filterWarehouses(nobody)).isEmpty();
    }

    @Test
    void aRangeThatEndsBeforeItStartsIsRejected() throws Exception {
        list(asStaff(), "from", "2026-03-06", "to", "2026-03-05").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
    }

    @ParameterizedTest
    @CsvSource({"status,LOST", "from,hôm qua", "to,31/12", "fromWarehouseId,HN01", "toWarehouseId,DN01", "hasLoss,có"})
    void unknownValuesAreRejectedOnTheirParameter(String name, String value) throws Exception {
        list(asStaff(), name, value).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value(name));
    }

    /** Kho đã ngừng vẫn lọc được phiếu cũ; kho không có trên phiếu nào thì không lộ ra (research R7). */
    @Test
    void theFilterOffersOnlyWarehousesOnTransfersISee() throws Exception {
        long unrelated = createWarehouse("INV");
        long secret = createWarehouse("INV");
        createTransfer(transferBetween(warehouse, secret));
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", third);

        assertThat(filterWarehouses(asReceiver())).containsExactlyInAnyOrder(warehouse, destination, third);
        assertThat(filterWarehouses(asStaff())).containsExactlyInAnyOrder(warehouse, destination, third, secret);
        assertThat(filterWarehouses(asAdmin())).contains(warehouse, destination, third, secret)
                .doesNotContain(unrelated);
    }

    @Test
    void theFilterWarehousesAreSortedAndShowOnlyTheirName() throws Exception {
        JsonNode warehouses = read(send(HttpMethod.GET, TRANSFERS + "/warehouses", null, asStaff()));
        assertThat(warehouses.findValuesAsText("code")).isSorted().hasSize(3);
        assertThat(warehouses.get(0).fieldNames()).toIterable().containsExactlyInAnyOrder("id", "code", "name");
    }
}
