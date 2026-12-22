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
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T018: ai thấy và làm được gì với phiếu của kho nào (FR-001 đến FR-003, SC-004). */
class DocumentScopeTest extends InventoryTestBase {

    private static final long MISSING = 999_999_999L;

    private JsonNode document;
    private long manager;

    @BeforeEach
    void document() throws Exception {
        document = create(receipt(line(createSku(), 1)));
        manager = createUser(uniqueEmail("inv-manager"), DEFAULT_PASSWORD, "MANAGER");
    }

    /** Mọi endpoint có {id}, body hợp lệ. Story sau thêm endpoint thì thêm dòng ở đây. */
    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of(HttpMethod.GET, "", null),
                Arguments.of(HttpMethod.PATCH, "",
                        Map.of("reason", "OPENING", "documentDate", "2026-01-01", "lines", List.of(), "version", 0)),
                Arguments.of(HttpMethod.POST, "/confirm", Map.of("version", 0)),
                Arguments.of(HttpMethod.POST, "/compensations", Map.of("note", "Ghi nhầm", "lines", List.of())),
                Arguments.of(HttpMethod.POST, "/cancel", Map.of("version", 0)),
                Arguments.of(HttpMethod.DELETE, "?version=0", null));
    }

    private JsonNode bodyWithoutTimeAndPath(ResultActions result) throws Exception {
        ObjectNode body = (ObjectNode) read(result.andExpect(status().isForbidden()));
        body.remove(List.of("timestamp", "path"));
        return body;
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpoints")
    void outsidersCannotTellAMissingDocumentFromAnotherWarehouses(HttpMethod method, String suffix, Object body)
            throws Exception {
        long elsewhere = createStaff(createWarehouse("INV4"));
        for (RequestPostProcessor who : List.of(asRole(elsewhere, "STAFF"), asRole(manager, "MANAGER"))) {
            JsonNode existing = bodyWithoutTimeAndPath(send(method, path(document) + suffix, body, who));
            JsonNode missing = bodyWithoutTimeAndPath(send(method, DOCUMENTS + "/" + MISSING + suffix, body, who));
            assertThat(existing).isEqualTo(missing);
            assertThat(existing.get("code").asText()).isEqualTo("FORBIDDEN");
        }
        assertThat(reload(document)).isEqualTo(document);
    }

    @Test
    void adminGetsNotFoundForAMissingDocument() throws Exception {
        send(HttpMethod.GET, DOCUMENTS + "/" + MISSING, null, asAdmin()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
        send(HttpMethod.GET, path(document), null, asAdmin()).andExpect(status().isOk());
    }

    @Test
    void assignedManagerReadsButCannotWrite() throws Exception {
        assignToWarehouse(warehouse, manager);
        send(HttpMethod.GET, path(document), null, asRole(manager, "MANAGER")).andExpect(status().isOk());
        send(HttpMethod.POST, path(document) + "/confirm", Map.of("version", document.get("version").asLong()),
                asRole(manager, "MANAGER")).andExpect(status().isForbidden());
    }

    @Test
    void creatingInAWarehouseOutsideMyScopeIsForbidden() throws Exception {
        Map<String, Object> body = receipt();
        body.put("warehouseId", createWarehouse("INV5"));
        JsonNode other = bodyWithoutTimeAndPath(send(HttpMethod.POST, DOCUMENTS, body, asStaff()));
        body.put("warehouseId", MISSING);
        assertThat(bodyWithoutTimeAndPath(send(HttpMethod.POST, DOCUMENTS, body, asStaff()))).isEqualTo(other);
    }

    @Test
    void listOnlyContainsMyWarehouses() throws Exception {
        long elsewhere = createStaff(createWarehouse("INV6"));
        assertThat(total(asRole(elsewhere, "STAFF"))).isZero();
        assertThat(total(asStaff())).isEqualTo(1);
        long nowhere = createUser(uniqueEmail("inv-nowhere"), DEFAULT_PASSWORD, "STAFF");
        assertThat(total(asRole(nowhere, "STAFF"))).isZero();
        assertThat(total(asAdmin())).isGreaterThanOrEqualTo(1);
    }

    private int total(RequestPostProcessor who) throws Exception {
        return read(send(HttpMethod.GET, DOCUMENTS, null, who).andExpect(status().isOk()))
                .get("totalElements").asInt();
    }

    @Test
    void beingRemovedFromTheWarehouseTakesEffectAtOnce() throws Exception {
        jdbc.update("delete from warehouse_assignment where warehouse_id = ? and user_id = ?", warehouse, staff);
        send(HttpMethod.GET, path(document), null, asStaff()).andExpect(status().isForbidden());
        confirm(document).andExpect(status().isForbidden());
        assertThat(total(asStaff())).isZero();
    }
}
