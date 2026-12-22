package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T016: ai thấy và làm được gì với phiếu chuyển, theo đầu kho và trạng thái (FR-007 đến FR-012, SC-005). */
class TransferScopeTest extends TransferTestBase {

    private static final long MISSING = 999_999_999L;

    private JsonNode transfer;
    private long both;
    private long sourceManager;
    private long destinationManager;
    private long outsider;

    @BeforeEach
    void people() throws Exception {
        transfer = createTransfer(transfer(line(createSku(), 1)));
        both = createStaff(warehouse);
        assignToWarehouse(destination, both);
        sourceManager = createManager(warehouse);
        destinationManager = createManager(destination);
        outsider = createStaff(createWarehouse("INV"));
    }

    private RequestPostProcessor as(String who) {
        return switch (who) {
            case "ADMIN" -> asAdmin();
            case "SOURCE" -> asStaff();
            case "DESTINATION" -> asReceiver();
            case "BOTH" -> asRole(both, "STAFF");
            case "SOURCE_MANAGER" -> asRole(sourceManager, "MANAGER");
            case "DESTINATION_MANAGER" -> asRole(destinationManager, "MANAGER");
            case "OUTSIDER" -> asRole(outsider, "STAFF");
            default -> throw new IllegalArgumentException(who);
        };
    }

    /** Cột cuối: các bước người đó làm được, - là không bước nào; HIDDEN là không được xem phiếu. */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "ADMIN,               DRAFT,      -",
            "ADMIN,               IN_TRANSIT, -",
            "ADMIN,               CANCELLED,  -",
            "SOURCE,              DRAFT,      canShip",
            "SOURCE,              IN_TRANSIT, canReturn",
            "SOURCE,              RECEIVED,   -",
            "SOURCE,              RETURNED,   -",
            "SOURCE,              CANCELLED,  -",
            "DESTINATION,         DRAFT,      HIDDEN",
            "DESTINATION,         IN_TRANSIT, canReceive",
            "DESTINATION,         RECEIVED,   -",
            "DESTINATION,         RETURNED,   -",
            "DESTINATION,         CANCELLED,  HIDDEN",
            "BOTH,                DRAFT,      canShip",
            "BOTH,                IN_TRANSIT, canReceive canReturn",
            "SOURCE_MANAGER,      DRAFT,      -",
            "SOURCE_MANAGER,      IN_TRANSIT, -",
            "DESTINATION_MANAGER, DRAFT,      HIDDEN",
            "DESTINATION_MANAGER, IN_TRANSIT, -",
            "DESTINATION_MANAGER, CANCELLED,  HIDDEN",
            "OUTSIDER,            DRAFT,      HIDDEN",
            "OUTSIDER,            IN_TRANSIT, HIDDEN",
            "OUTSIDER,            RECEIVED,   HIDDEN"})
    void readingFollowsEndAndStatus(String who, String status, String expected) throws Exception {
        moveTo(transfer.get("id").asLong(), status);

        ResultActions result = send(HttpMethod.GET, transferPath(transfer), null, as(who));
        List<String> listed = read(send(HttpMethod.GET, TRANSFERS + "?size=100", null, as(who))
                .andExpect(status().isOk())).at("/content").findValuesAsText("code");

        if (expected.equals("HIDDEN")) {
            result.andExpect(status().isForbidden());
            assertThat(listed).doesNotContain(transfer.get("code").asText());
            return;
        }
        JsonNode view = read(result.andExpect(status().isOk()));
        assertThat(Stream.of("canShip", "canReceive", "canReturn").filter(flag -> view.get(flag).asBoolean()))
                .containsExactlyInAnyOrder(expected.equals("-") ? new String[0] : expected.split(" "));
        assertThat(listed).containsOnlyOnce(transfer.get("code").asText());
    }

    /** Mọi endpoint có {id}, body hợp lệ. Story sau thêm endpoint thì thêm dòng ở đây. */
    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "", null),
                Arguments.of(HttpMethod.POST, "/ship", Map.of("version", 0)),
                Arguments.of(HttpMethod.POST, "/receive",
                        Map.of("lines", List.of(Map.of("skuId", 1, "receivedQuantity", 1)))),
                Arguments.of(HttpMethod.POST, "/return", Map.of("reason", "Xe hỏng")),
                Arguments.of(HttpMethod.PATCH, "", Map.of("toWarehouseId", 1, "documentDate", "2026-01-01",
                        "lines", List.of(), "version", 0)),
                Arguments.of(HttpMethod.POST, "/cancel", Map.of("version", 0)),
                Arguments.of(HttpMethod.DELETE, "?version=0", null));
    }

    private JsonNode refusal(ResultActions result) throws Exception {
        ObjectNode body = (ObjectNode) read(result.andExpect(status().isForbidden()));
        body.remove(List.of("timestamp", "path"));
        return body;
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void hiddenAndMissingTransfersLookTheSame(HttpMethod method, String suffix, Object body) throws Exception {
        for (String who : List.of("DESTINATION", "OUTSIDER")) {
            JsonNode existing = refusal(send(method, transferPath(transfer) + suffix, body, as(who)));
            JsonNode missing = refusal(send(method, TRANSFERS + "/" + MISSING + suffix, body, as(who)));
            assertThat(existing).as(who).isEqualTo(missing);
            assertThat(existing.get("code").asText()).isEqualTo("FORBIDDEN");
        }
        assertThat(reloadTransfer(transfer)).isEqualTo(transfer);
    }

    @Test
    void adminGetsNotFoundForAMissingTransfer() throws Exception {
        send(HttpMethod.GET, TRANSFERS + "/" + MISSING, null, asAdmin()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
    }

    @Test
    void destinationStaffCannotActForTheSource() throws Exception {
        JsonNode mine = refusal(send(HttpMethod.POST, TRANSFERS, transfer(), asReceiver()));
        assertThat(refusal(send(HttpMethod.POST, TRANSFERS, transferBetween(MISSING, destination), asReceiver())))
                .isEqualTo(mine);

        moveTo(transfer.get("id").asLong(), "IN_TRANSIT");
        ship(transfer, asReceiver()).andExpect(status().isForbidden());
    }

    /** Người gửi không tự xác nhận hộ người nhận, trừ khi được phân cả hai kho (FR-007). */
    @Test
    void onlyDestinationStaffReceives() throws Exception {
        moveTo(transfer.get("id").asLong(), "IN_TRANSIT");
        long sku = transfer.at("/lines/0/skuId").asLong();
        for (String who : List.of("SOURCE", "SOURCE_MANAGER", "DESTINATION_MANAGER", "ADMIN", "OUTSIDER")) {
            receive(transfer, as(who), received(sku, 1)).andExpect(status().isForbidden());
        }
        assertThat(reloadTransfer(transfer).get("status").asText()).isEqualTo("IN_TRANSIT");

        receive(transfer, as("BOTH"), received(sku, 1)).andExpect(status().isOk());
    }

    /** Người nhận không tự trả hàng về hộ kho đi, trừ khi được phân cả hai kho (FR-007). */
    @Test
    void onlySourceStaffSendsBack() throws Exception {
        long sku = createSku();
        stockUp(sku, 1);
        JsonNode shipped = createShipped(transfer(line(sku, 1)));
        for (String who : List.of("DESTINATION", "SOURCE_MANAGER", "DESTINATION_MANAGER", "ADMIN", "OUTSIDER")) {
            sendBack(shipped, as(who), "Xe hỏng").andExpect(status().isForbidden());
        }
        assertThat(reloadTransfer(shipped)).isEqualTo(shipped);

        sendBack(shipped, as("BOTH"), "Xe hỏng").andExpect(status().isOk());
    }

    /** Kho đến thấy phiếu đang chuyển nhưng câu trả lời là không có quyền, không phải "phiếu không còn là nháp" (FR-007). */
    @Test
    void seeingATransferAtTheDestinationDoesNotAllowChangingIt() throws Exception {
        moveTo(transfer.get("id").asLong(), "IN_TRANSIT");
        Map<String, Object> edit = Map.of("toWarehouseId", destination, "documentDate", "2026-01-01",
                "lines", List.of(), "version", 0);
        send(HttpMethod.PATCH, transferPath(transfer), edit, asReceiver()).andExpect(status().isForbidden());
        send(HttpMethod.POST, transferPath(transfer) + "/cancel", Map.of("version", 0), asReceiver())
                .andExpect(status().isForbidden());
        send(HttpMethod.DELETE, transferPath(transfer) + "?version=0", null, asReceiver())
                .andExpect(status().isForbidden());
    }

    @Test
    void beingRemovedFromTheWarehouseTakesEffectAtOnce() throws Exception {
        jdbc.update("delete from warehouse_assignment where warehouse_id = ? and user_id = ?", warehouse, staff);
        send(HttpMethod.GET, transferPath(transfer), null, asStaff()).andExpect(status().isForbidden());
        ship(transfer).andExpect(status().isForbidden());
        assertThat(read(send(HttpMethod.GET, TRANSFERS, null, asStaff())).get("totalElements").asInt()).isZero();
    }

    @Test
    void seeingATransferDoesNotOpenTheOtherWarehouse() throws Exception {
        long sku = createSku();
        stockUp(sku, 5);
        createShipped(transfer(line(sku, 5)));

        send(HttpMethod.GET, "/api/stock?warehouseId=" + warehouse, null, asReceiver())
                .andExpect(status().isForbidden());
        send(HttpMethod.GET, "/api/warehouses/" + warehouse + "/skus/" + sku + "/ledger", null, asReceiver())
                .andExpect(status().isForbidden());
        send(HttpMethod.GET, "/api/stock?warehouseId=" + destination, null, asStaff())
                .andExpect(status().isForbidden());
    }
}
