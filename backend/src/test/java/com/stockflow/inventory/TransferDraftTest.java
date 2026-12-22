package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T042: sửa, hủy và xóa phiếu chuyển nháp (US5). */
class TransferDraftTest extends TransferTestBase {

    private static final long MISSING = 999_999_999L;

    private static LocalDate todayInVietnam() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    /** Body PATCH giữ nguyên mọi thứ của phiếu, chỉ thay dòng hàng. */
    @SafeVarargs
    private static Map<String, Object> edited(JsonNode transfer, Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("toWarehouseId", transfer.at("/toWarehouse/id").asLong());
        body.put("documentDate", transfer.get("documentDate").asText());
        body.put("note", transfer.get("note").isNull() ? null : transfer.get("note").asText());
        body.put("lines", List.of(lines));
        body.put("version", transfer.get("version").asLong());
        return body;
    }

    private static Map<String, Object> with(Map<String, Object> body, String field, Object value) {
        body.put(field, value);
        return body;
    }

    private ResultActions edit(JsonNode transfer, Map<String, Object> body, RequestPostProcessor who)
            throws Exception {
        return send(HttpMethod.PATCH, transferPath(transfer), body, who);
    }

    private ResultActions edit(JsonNode transfer, Map<String, Object> body) throws Exception {
        return edit(transfer, body, asStaff());
    }

    private ResultActions cancel(JsonNode transfer) throws Exception {
        return send(HttpMethod.POST, transferPath(transfer) + "/cancel",
                Map.of("version", transfer.get("version").asLong()), asStaff());
    }

    private ResultActions delete(JsonNode transfer) throws Exception {
        return send(HttpMethod.DELETE, transferPath(transfer) + "?version=" + transfer.get("version").asLong(), null,
                asStaff());
    }

    private boolean used(long sku) throws Exception {
        return read(send(HttpMethod.GET, "/api/skus/" + sku, null, asStaff())).get("used").asBoolean();
    }

    private void rejected(JsonNode transfer, Map<String, Object> body, String field) throws Exception {
        edit(transfer, body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
    }

    @Test
    void everythingButTheSourceChangesInOneSave() throws Exception {
        long kept = createSku();
        long removed = createSku();
        long added = createSku();
        stockUp(kept, 10);
        JsonNode draft = createTransfer(transfer(line(removed, 1), line(kept, 4)));
        long other = createWarehouse("INV");
        long colleague = createStaff(warehouse);
        String yesterday = todayInVietnam().minusDays(1).toString();

        Map<String, Object> body = edited(draft, line(kept, 6), line(added, 2));
        body.put("toWarehouseId", other);
        body.put("documentDate", yesterday);
        body.put("note", "  Đổi xe  ");
        JsonNode saved = read(edit(draft, body, asRole(colleague, "STAFF")).andExpect(status().isOk()));

        assertThat(saved.get("code")).isEqualTo(draft.get("code"));
        assertThat(saved.get("status").asText()).isEqualTo("DRAFT");
        assertThat(saved.at("/fromWarehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(saved.at("/toWarehouse/id").asLong()).isEqualTo(other);
        assertThat(saved.get("documentDate").asText()).isEqualTo(yesterday);
        assertThat(saved.get("note").asText()).isEqualTo("Đổi xe");
        assertThat(saved.get("lines").findValuesAsText("skuId"))
                .containsExactly(String.valueOf(kept), String.valueOf(added));
        assertThat(saved.get("lines").findValuesAsText("quantity")).containsExactly("6", "2");
        assertThat(saved.at("/createdBy/id").asLong()).isEqualTo(staff);
        assertThat(saved.at("/updatedBy/id").asLong()).isEqualTo(colleague);
        assertThat(saved.get("version").asLong()).isGreaterThan(draft.get("version").asLong());
        assertThat(reloadTransfer(draft)).isEqualTo(saved);
        assertThat(quantity(kept)).isEqualTo(10);
        assertThat(quantityAt(other, kept)).isNull();
    }

    @Test
    void changingOnlyALineStillRaisesTheVersion() throws Exception {
        long sku = createSku();
        JsonNode draft = createTransfer(transfer(line(sku, 1)));

        JsonNode saved = read(edit(draft, edited(draft, line(sku, 2))).andExpect(status().isOk()));

        assertThat(saved.get("version").asLong()).isGreaterThan(draft.get("version").asLong());
        assertThat(saved.at("/lines/0/quantity").asInt()).isEqualTo(2);
    }

    @Test
    void linesCanSwapPlacesOrAllGo() throws Exception {
        long a = createSku();
        long b = createSku();
        JsonNode draft = createTransfer(transfer(line(a, 1), line(b, 2)));

        JsonNode swapped = read(edit(draft, edited(draft, line(b, 2), line(a, 1))).andExpect(status().isOk()));
        assertThat(swapped.get("lines").findValuesAsText("skuId"))
                .containsExactly(String.valueOf(b), String.valueOf(a));

        JsonNode empty = read(edit(swapped, edited(swapped)).andExpect(status().isOk()));
        assertThat(empty.get("lines")).isEmpty();
    }

    @Test
    void sendingAnotherSourceDoesNotMoveTheTransfer() throws Exception {
        JsonNode draft = createTransfer(transfer());
        long other = createWarehouse("INV");
        assignToWarehouse(other, staff);

        JsonNode saved = read(edit(draft, with(edited(draft), "fromWarehouseId", other)).andExpect(status().isOk()));

        assertThat(saved.at("/fromWarehouse/id").asLong()).isEqualTo(warehouse);
    }

    @Test
    void editingFollowsTheSameRulesAsCreating() throws Exception {
        long sku = createSku();
        JsonNode draft = createTransfer(transfer(line(sku, 1)));

        rejected(draft, with(edited(draft), "toWarehouseId", warehouse), "toWarehouseId");
        rejected(draft, with(edited(draft), "toWarehouseId", MISSING), "toWarehouseId");
        rejected(draft, with(edited(draft), "toWarehouseId", null), "toWarehouseId");
        rejected(draft, with(edited(draft), "documentDate", null), "documentDate");
        rejected(draft, with(edited(draft), "documentDate", todayInVietnam().plusDays(1).toString()), "documentDate");
        rejected(draft, with(edited(draft), "note", "x".repeat(501)), "note");
        rejected(draft, with(edited(draft), "lines", null), "lines");
        rejected(draft, edited(draft, line(sku, 0)), "lines[0].quantity");
        rejected(draft, edited(draft, line(sku, 1), line(sku, 2)), "lines[1].skuId");
        rejected(draft, edited(draft, line(MISSING, 1)), "lines[0].skuId");

        assertThat(reloadTransfer(draft)).isEqualTo(draft);
    }

    @Test
    void closedDestinationsAndStoppedSkusAreRefused() throws Exception {
        long stopped = createSku();
        JsonNode draft = createTransfer(transfer());
        long closed = createWarehouse("INV");
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", closed);
        jdbc.update("update sku set status = 'INACTIVE' where id = ?", stopped);

        edit(draft, with(edited(draft), "toWarehouseId", closed)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("toWarehouseId"));
        edit(draft, edited(draft, line(stopped, 1))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATALOG_INACTIVE"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("lines[0].skuId"));

        assertThat(reloadTransfer(draft)).isEqualTo(draft);
    }

    /** Kho đến ngừng khi phiếu còn nháp thì vẫn có đường ra: đổi kho đến, hoặc hủy (spec, Edge Cases). */
    @Test
    void aDraftToAClosedDestinationCanBeRedirectedOrCancelled() throws Exception {
        JsonNode redirected = createTransfer(transfer());
        JsonNode cancelled = createTransfer(transfer());
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", destination);

        edit(redirected, with(edited(redirected), "toWarehouseId", createWarehouse("INV"))).andExpect(status().isOk());
        cancel(cancelled).andExpect(status().isOk());
    }

    @Test
    void aCancelledDraftStaysReadableForTheSource() throws Exception {
        long sku = createSku();
        stockUp(sku, 5);
        JsonNode draft = createTransfer(transfer(line(sku, 5)));

        JsonNode cancelled = read(cancel(draft).andExpect(status().isOk()));

        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(cancelled.at("/cancelledBy/id").asLong()).isEqualTo(staff);
        assertThat(cancelled.get("cancelledAt").isNull()).isFalse();
        assertThat(cancelled.get("shippedBy").isNull()).isTrue();
        assertThat(cancelled.get("canShip").asBoolean()).isFalse();
        assertThat(cancelled.get("lines")).hasSize(1);
        assertThat(reloadTransfer(draft)).isEqualTo(cancelled);
        assertThat(quantity(sku)).isEqualTo(5);
        assertThat(ledgerCount(sku)).isEqualTo(1);
    }

    @Test
    void aDeletedDraftDisappearsAndItsNumberIsNotReused() throws Exception {
        long sku = createSku();
        JsonNode draft = createTransfer(transfer(line(sku, 5)));
        assertThat(used(sku)).isTrue();

        delete(draft).andExpect(status().isNoContent());

        assertThat(read(send(HttpMethod.GET, TRANSFERS, null, asStaff())).get("totalElements").asInt()).isZero();
        send(HttpMethod.GET, transferPath(draft), null, asStaff()).andExpect(status().isForbidden());
        send(HttpMethod.GET, transferPath(draft), null, asAdmin()).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from stock_transfer_line where transfer_id = ?",
                Integer.class, draft.get("id").asLong())).isZero();
        assertThat(used(sku)).isFalse();
        assertThat(createTransfer(transfer()).get("code").asText()).isGreaterThan(draft.get("code").asText());
    }

    @Test
    void theVersionIsRequired() throws Exception {
        JsonNode draft = createTransfer(transfer());
        rejected(draft, with(edited(draft), "version", null), "version");
        send(HttpMethod.POST, transferPath(draft) + "/cancel", Map.of(), asStaff()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        for (String query : List.of("", "?version=", "?version=abc")) {
            send(HttpMethod.DELETE, transferPath(draft) + query, null, asStaff()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        }
        assertThat(reloadTransfer(draft)).isEqualTo(draft);
    }

    @Test
    void anOldVersionIsStale() throws Exception {
        long sku = createSku();
        JsonNode old = createTransfer(transfer(line(sku, 1)));
        JsonNode current = read(edit(old, edited(old, line(sku, 2))).andExpect(status().isOk()));

        for (ResultActions refused : List.of(edit(old, edited(old, line(sku, 3))), cancel(old), delete(old),
                ship(old))) {
            refused.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_DATA"));
        }
        assertThat(reloadTransfer(old)).isEqualTo(current);
    }

    @ParameterizedTest
    @ValueSource(strings = {"IN_TRANSIT", "RECEIVED", "RETURNED", "CANCELLED"})
    void onlyDraftsCanBeChanged(String state) throws Exception {
        long sku = createSku();
        JsonNode transfer = createTransfer(transfer(line(sku, 1)));
        moveTo(transfer.get("id").asLong(), state);
        JsonNode before = reloadTransfer(transfer);

        for (ResultActions refused : List.of(edit(before, edited(before, line(sku, 2))), cancel(before),
                delete(before))) {
            refused.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DOCUMENT_NOT_DRAFT"));
        }
        assertThat(reloadTransfer(transfer)).isEqualTo(before);
    }

    @RepeatedTest(10)
    void shippingAndEditingAtOnceLetExactlyOneWin() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode draft = createTransfer(transfer(line(sku, 4)));

        List<Integer> statuses = together(() -> statusOf(ship(draft)),
                () -> statusOf(edit(draft, edited(draft, line(sku, 7)))));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        boolean shipped = statuses.get(0) == 200;
        JsonNode after = reloadTransfer(draft);
        assertThat(after.get("status").asText()).isEqualTo(shipped ? "IN_TRANSIT" : "DRAFT");
        assertThat(after.at("/lines/0/quantity").asInt()).isEqualTo(shipped ? 4 : 7);
        assertThat(quantity(sku)).isEqualTo(shipped ? 6 : 10);
    }

    @RepeatedTest(10)
    void shippingAndCancellingAtOnceLetExactlyOneWin() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode draft = createTransfer(transfer(line(sku, 4)));

        List<Integer> statuses = together(() -> statusOf(ship(draft)), () -> statusOf(cancel(draft)));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        boolean shipped = statuses.get(0) == 200;
        assertThat(reloadTransfer(draft).get("status").asText()).isEqualTo(shipped ? "IN_TRANSIT" : "CANCELLED");
        assertThat(quantity(sku)).isEqualTo(shipped ? 6 : 10);
    }

    /** Xuất thua thì phiếu đã mất hẳn, nên trả lời như phiếu không tồn tại. */
    @RepeatedTest(10)
    void shippingAndDeletingAtOnceLetExactlyOneWin() throws Exception {
        long sku = createSku();
        stockUp(sku, 10);
        JsonNode draft = createTransfer(transfer(line(sku, 4)));

        List<Integer> statuses = together(() -> statusOf(ship(draft)), () -> statusOf(delete(draft)));

        assertThat(statuses).isIn(List.of(200, 409), List.of(403, 204));
        boolean shipped = statuses.get(0) == 200;
        assertThat(quantity(sku)).isEqualTo(shipped ? 6 : 10);
        assertThat(ledgerCount(sku)).isEqualTo(shipped ? 2 : 1);
        send(HttpMethod.GET, transferPath(draft), null, asStaff())
                .andExpect(shipped ? status().isOk() : status().isForbidden());
    }
}
