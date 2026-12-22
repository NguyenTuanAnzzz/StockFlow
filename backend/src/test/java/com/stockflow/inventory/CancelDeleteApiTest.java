package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** T053: hủy và xóa phiếu nháp (US6, FR-004 đến FR-007, FR-038). */
class CancelDeleteApiTest extends InventoryTestBase {

    private ResultActions cancel(JsonNode document) throws Exception {
        return send(HttpMethod.POST, path(document) + "/cancel",
                Map.of("version", document.get("version").asLong()), asStaff());
    }

    private ResultActions delete(JsonNode document) throws Exception {
        return send(HttpMethod.DELETE, path(document) + "?version=" + document.get("version").asLong(), null,
                asStaff());
    }

    private boolean used(long sku) throws Exception {
        return read(send(HttpMethod.GET, "/api/skus/" + sku, null, asStaff())).get("used").asBoolean();
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private void assertNothingWorksAnymore(JsonNode document, long sku) throws Exception {
        for (ResultActions refused : List.of(update(document, patch(document, line(sku, 9))), confirm(document),
                cancel(document), delete(document))) {
            refused.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DOCUMENT_NOT_DRAFT"));
        }
    }

    @Test
    void aCancelledDraftStaysReadableAndIsFinal() throws Exception {
        long sku = createSku();
        JsonNode draft = create(receipt(line(sku, 5)));

        JsonNode cancelled = read(cancel(draft).andExpect(status().isOk()));

        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(cancelled.at("/cancelledBy/id").asLong()).isEqualTo(staff);
        assertThat(cancelled.get("cancelledAt").isNull()).isFalse();
        assertThat(cancelled.get("confirmedBy").isNull()).isTrue();
        assertThat(cancelled.get("lines")).hasSize(1);
        assertThat(reload(draft)).isEqualTo(cancelled);
        assertThat(quantity(sku)).isNull();
        assertNothingWorksAnymore(cancelled, sku);
        assertThat(reload(draft)).isEqualTo(cancelled);
    }

    @Test
    void aConfirmedDocumentCanBeNeitherCancelledNorDeleted() throws Exception {
        long sku = createSku();
        JsonNode confirmed = createConfirmed(receipt(line(sku, 5)));
        assertNothingWorksAnymore(confirmed, sku);
        assertThat(quantity(sku)).isEqualTo(5);
    }

    @Test
    void aDeletedDraftDisappearsAndItsNumberIsNotReused() throws Exception {
        long sku = createSku();
        JsonNode draft = create(receipt(line(sku, 5)));

        delete(draft).andExpect(status().isNoContent());

        assertThat(read(send(HttpMethod.GET, DOCUMENTS, null, asStaff())).get("totalElements").asInt()).isZero();
        send(HttpMethod.GET, path(draft), null, asStaff()).andExpect(status().isForbidden());
        send(HttpMethod.GET, path(draft), null, asAdmin()).andExpect(status().isNotFound());
        assertThat(count("select count(*) from stock_document_line where document_id = ?",
                draft.get("id").asLong())).isZero();
        assertThat(quantity(sku)).isNull();
        assertThat(create(receipt()).get("code").asText()).isGreaterThan(draft.get("code").asText());
    }

    @Test
    void deletingFreesTheSkuButCancellingDoesNot() throws Exception {
        long deleted = createSku();
        long cancelled = createSku();
        JsonNode toDelete = create(receipt(line(deleted, 1)));
        JsonNode toCancel = create(receipt(line(cancelled, 1)));
        assertThat(used(deleted)).isTrue();

        delete(toDelete).andExpect(status().isNoContent());
        cancel(toCancel).andExpect(status().isOk());

        assertThat(used(deleted)).isFalse();
        assertThat(used(cancelled)).isTrue();
    }

    @Test
    void aDraftCompensationCanBeCancelledOrDeleted() throws Exception {
        JsonNode original = createConfirmed(receipt(line(createSku(), 5)));
        Map<String, Object> body = Map.of("note", "Ghi nhầm", "lines", List.of());
        String compensations = path(original) + "/compensations";
        JsonNode first = read(send(HttpMethod.POST, compensations, body, asStaff()).andExpect(status().isCreated()));
        JsonNode second = read(send(HttpMethod.POST, compensations, body, asStaff()).andExpect(status().isCreated()));

        cancel(first).andExpect(status().isOk());
        delete(second).andExpect(status().isNoContent());

        JsonNode left = reload(original).get("compensations");
        assertThat(left).hasSize(1);
        assertThat(left.at("/0/status").asText()).isEqualTo("CANCELLED");
    }

    @Test
    void theVersionIsRequired() throws Exception {
        JsonNode draft = create(receipt());
        send(HttpMethod.POST, path(draft) + "/cancel", Map.of(), asStaff()).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        for (String query : List.of("", "?version=", "?version=abc")) {
            send(HttpMethod.DELETE, path(draft) + query, null, asStaff()).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        }
        assertThat(reload(draft)).isEqualTo(draft);
    }

    @Test
    void anOldVersionIsStale() throws Exception {
        JsonNode old = create(receipt());
        update(old, patch(old, line(createSku(), 1))).andExpect(status().isOk());
        for (ResultActions refused : List.of(cancel(old), delete(old))) {
            refused.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("STALE_DATA"));
        }
        assertThat(reload(old).get("status").asText()).isEqualTo("DRAFT");
    }

    @RepeatedTest(10)
    void confirmingAndCancellingAtOnceLetsExactlyOneWin() throws Exception {
        long sku = createSku();
        JsonNode draft = create(receipt(line(sku, 5)));

        List<ResultActions> results = together(() -> confirm(draft), () -> cancel(draft));

        assertThat(results).extracting(InventoryTestBase::statusOf).containsExactlyInAnyOrder(200, 409);
        boolean confirmed = statusOf(results.get(0)) == 200;
        assertThat(reload(draft).get("status").asText()).isEqualTo(confirmed ? "CONFIRMED" : "CANCELLED");
        assertThat(quantity(sku)).isEqualTo(confirmed ? 5L : null);
    }

    @RepeatedTest(10)
    void confirmingAndDeletingAtOnceLetsExactlyOneWin() throws Exception {
        long sku = createSku();
        JsonNode draft = create(receipt(line(sku, 5)));

        List<ResultActions> results = together(() -> confirm(draft), () -> delete(draft));

        if (statusOf(results.get(0)) == 200) {
            results.get(1).andExpect(status().isConflict());
            assertThat(reload(draft).get("status").asText()).isEqualTo("CONFIRMED");
            assertThat(quantity(sku)).isEqualTo(5);
            assertLedgerMatchesStock(sku);
        } else {
            results.get(0).andExpect(status().isForbidden());
            results.get(1).andExpect(status().isNoContent());
            assertThat(quantity(sku)).isNull();
        }
    }
}
