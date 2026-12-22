package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T042: tra thẻ kho của một SKU ở một kho (US4, FR-031, FR-032, FR-034, FR-036, SC-006). */
class LedgerApiTest extends InventoryTestBase {

    private static final long MISSING = 999_999_999L;

    private static String ledgerPath(long warehouseId, long sku) {
        return "/api/warehouses/" + warehouseId + "/skus/" + sku + "/ledger";
    }

    /** @param params các cặp tên, giá trị */
    private ResultActions ledger(RequestPostProcessor who, long warehouseId, long sku, Object... params)
            throws Exception {
        MockHttpServletRequestBuilder req = get(ledgerPath(warehouseId, sku)).with(who);
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i].toString(), params[i + 1].toString());
        }
        return mockMvc.perform(req);
    }

    private JsonNode found(long sku, Object... params) throws Exception {
        return read(ledger(asStaff(), warehouse, sku, params).andExpect(status().isOk()));
    }

    /** Mỗi dòng viết thành "thay đổi=tồn sau", giữ thứ tự server trả về. */
    private static List<String> rows(JsonNode view) {
        List<String> rows = new ArrayList<>();
        view.at("/entries/content").forEach(e -> rows.add(e.get("change").asInt() + "=" + e.get("balanceAfter").asLong()));
        return rows;
    }

    private static List<Long> balances(JsonNode view) {
        return List.of(view.get("openingBalance").asLong(), view.get("closingBalance").asLong());
    }

    /** Thẻ kho không cho sửa, nên tạm tắt trigger để dời lúc xác nhận về quá khứ, chỉ trong database test. */
    private void confirmedAt(JsonNode document, String instant) {
        Timestamp at = Timestamp.from(Instant.parse(instant));
        long id = document.get("id").asLong();
        transactions.executeWithoutResult(tx -> {
            jdbc.execute("set local session_replication_role = replica");
            jdbc.update("update stock_document set confirmed_at = ? where id = ?", at, id);
            jdbc.update("update stock_ledger set confirmed_at = ? where document_line_id in "
                    + "(select id from stock_document_line where document_id = ?)", at, id);
        });
    }

    /** Nhập 20 ngày 1/3, xuất 4 ngày 5/3, xuất 6 ngày 10/3 (giờ Việt Nam). */
    private long skuWithThreeMovements() throws Exception {
        long sku = createSku();
        confirmedAt(createConfirmed(receipt(line(sku, 20))), "2026-03-01T03:00:00Z");
        confirmedAt(createConfirmed(issue(line(sku, 4))), "2026-03-05T03:00:00Z");
        confirmedAt(createConfirmed(issue(line(sku, 6))), "2026-03-10T03:00:00Z");
        return sku;
    }

    private JsonNode refusal(ResultActions result) throws Exception {
        ObjectNode body = (ObjectNode) read(result.andExpect(status().isForbidden()));
        body.remove(List.of("timestamp", "path"));
        return body;
    }

    @Test
    void everyMovementExplainsTheBalance() throws Exception {
        long sku = createSku();
        long other = createSku();
        JsonNode in = createConfirmed(receipt(line(sku, 20), line(other, 7)));
        createConfirmed(issue(line(sku, 4)));
        Map<String, Object> damaged = issue(line(sku, 6));
        damaged.put("reason", "DAMAGED");
        JsonNode out = createConfirmed(damaged);
        create(issue(line(sku, 1)));

        JsonNode view = found(sku);

        assertThat(rows(view)).containsExactly("20=20", "-4=16", "-6=10");
        assertThat(balances(view)).containsExactly(0L, 10L);
        assertThat(view.get("currentQuantity").asLong()).isEqualTo(10).isEqualTo(quantity(sku));
        assertThat(view.at("/warehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(view.at("/warehouse/code").isTextual()).isTrue();
        assertThat(view.at("/sku/id").asLong()).isEqualTo(sku);
        assertThat(view.at("/sku/code").asText()).isEqualTo(skuCode(sku));
        assertThat(view.at("/sku/productName").asText()).isEqualTo("Sản phẩm test");
        assertThat(view.at("/sku/variant").asText()).isEqualTo("Đen");
        assertThat(view.at("/sku/unit").asText()).isEqualTo("đôi");

        JsonNode first = view.at("/entries/content/0");
        assertThat(first.get("id").isIntegralNumber()).isTrue();
        assertThat(first.at("/document/id").asLong()).isEqualTo(in.get("id").asLong());
        assertThat(first.at("/document/code").asText()).isEqualTo(in.get("code").asText());
        assertThat(first.at("/document/kind").asText()).isEqualTo("RECEIPT");
        assertThat(first.at("/document/status").asText()).isEqualTo("CONFIRMED");
        assertThat(first.get("reason").asText()).isEqualTo("SUPPLIER");
        assertThat(first.get("confirmedAt").asText()).isEqualTo(in.get("confirmedAt").asText());
        assertThat(first.get("confirmedBy")).isEqualTo(in.get("confirmedBy"));

        JsonNode last = view.at("/entries/content/2");
        assertThat(last.at("/document/code").asText()).isEqualTo(out.get("code").asText());
        assertThat(last.at("/document/kind").asText()).isEqualTo("ISSUE");
        assertThat(last.get("reason").asText()).isEqualTo("DAMAGED");
    }

    @Test
    void anOldDocumentDateDoesNotChangeTheOrder() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 20)));
        Map<String, Object> backdated = receipt(line(sku, 5));
        backdated.put("documentDate", "2020-01-01");
        createConfirmed(backdated);

        assertThat(rows(found(sku))).containsExactly("20=20", "5=25");
        assertThat(rows(found(sku, "to", "2020-12-31"))).isEmpty();
    }

    @Test
    void aDateRangeHasItsOwnOpeningAndClosingBalance() throws Exception {
        long sku = skuWithThreeMovements();

        JsonNode middle = found(sku, "from", "2026-03-02", "to", "2026-03-09");
        assertThat(rows(middle)).containsExactly("-4=16");
        assertThat(balances(middle)).containsExactly(20L, 16L);
        assertThat(middle.get("currentQuantity").asLong()).isEqualTo(10);

        JsonNode quiet = found(sku, "from", "2026-03-06", "to", "2026-03-09");
        assertThat(rows(quiet)).isEmpty();
        assertThat(balances(quiet)).containsExactly(16L, 16L);

        JsonNode before = found(sku, "from", "2026-02-01", "to", "2026-02-28");
        assertThat(rows(before)).isEmpty();
        assertThat(balances(before)).containsExactly(0L, 0L);

        assertThat(rows(found(sku, "from", "2026-03-05"))).containsExactly("-4=16", "-6=10");
        JsonNode untilFifth = found(sku, "to", "2026-03-05");
        assertThat(rows(untilFifth)).containsExactly("20=20", "-4=16");
        assertThat(balances(untilFifth)).containsExactly(0L, 16L);
    }

    @Test
    void aDayStartsAndEndsAtMidnightInVietnam() throws Exception {
        long sku = createSku();
        confirmedAt(createConfirmed(receipt(line(sku, 1))), "2026-03-04T16:59:59.999999Z");
        confirmedAt(createConfirmed(receipt(line(sku, 2))), "2026-03-04T17:00:00Z");
        confirmedAt(createConfirmed(receipt(line(sku, 4))), "2026-03-05T16:59:59.999999Z");
        confirmedAt(createConfirmed(receipt(line(sku, 8))), "2026-03-05T17:00:00Z");

        JsonNode fifth = found(sku, "from", "2026-03-05", "to", "2026-03-05");

        assertThat(rows(fifth)).containsExactly("2=3", "4=7");
        assertThat(balances(fifth)).containsExactly(1L, 7L);
    }

    @Test
    void pagingKeepsTheBalancesOfTheWholeRange() throws Exception {
        long sku = skuWithThreeMovements();

        JsonNode first = found(sku, "from", "2026-03-01", "to", "2026-03-10", "size", 2);
        JsonNode second = found(sku, "from", "2026-03-01", "to", "2026-03-10", "size", 2, "page", 1);

        assertThat(rows(first)).containsExactly("20=20", "-4=16");
        assertThat(rows(second)).containsExactly("-6=10");
        assertThat(balances(first)).isEqualTo(balances(second)).containsExactly(0L, 10L);
        assertThat(second.at("/entries/page").asInt()).isEqualTo(1);
        assertThat(second.at("/entries/totalElements").asInt()).isEqualTo(3);
        assertThat(second.at("/entries/totalPages").asInt()).isEqualTo(2);
    }

    @Test
    void refusesARangeThatEndsBeforeItStarts() throws Exception {
        long sku = createSku();
        ledger(asStaff(), warehouse, sku, "from", "2026-03-06", "to", "2026-03-05").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("to"));
        ledger(asStaff(), warehouse, sku, "from", "hôm qua").andExpect(status().isBadRequest());
        // Năm ngoài khả năng của database: vẫn trả lời, không lỗi 500
        assertThat(rows(found(sku, "from", "-999999999-01-01", "to", "+999999999-12-31"))).isEmpty();
    }

    @Test
    void aSkuThatNeverMovedHasAnEmptyLedger() throws Exception {
        JsonNode view = found(createSku());
        assertThat(rows(view)).isEmpty();
        assertThat(balances(view)).containsExactly(0L, 0L);
        assertThat(view.get("currentQuantity").asLong()).isZero();
        assertThat(view.at("/entries/totalElements").asInt()).isZero();
    }

    @Test
    void onlyPeopleOfTheWarehouseAndAdminCanRead() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 3)));
        long manager = createUser(uniqueEmail("inv-manager"), DEFAULT_PASSWORD, "MANAGER");
        assignToWarehouse(warehouse, manager);
        ledger(asRole(manager, "MANAGER"), warehouse, sku).andExpect(status().isOk());
        ledger(asAdmin(), warehouse, sku).andExpect(status().isOk());

        long outsider = createStaff(createWarehouse("INV5"));
        JsonNode existing = refusal(ledger(asRole(outsider, "STAFF"), warehouse, sku));
        assertThat(existing.get("code").asText()).isEqualTo("FORBIDDEN");
        assertThat(refusal(ledger(asRole(outsider, "STAFF"), MISSING, sku))).isEqualTo(existing);
        assertThat(refusal(ledger(asRole(outsider, "STAFF"), warehouse, MISSING))).isEqualTo(existing);
    }

    @Test
    void sayWhatIsMissing() throws Exception {
        ledger(asAdmin(), MISSING, createSku()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        ledger(asStaff(), warehouse, MISSING).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKU_NOT_FOUND"));
    }

    @Test
    void nobodyCanChangeTheLedger() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 3)));
        for (HttpMethod method : List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            for (RequestPostProcessor who : List.of(asStaff(), asRole(staff, "MANAGER"), asAdmin())) {
                mockMvc.perform(request(method, ledgerPath(warehouse, sku)).with(who)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                        .andExpect(status().isMethodNotAllowed());
            }
        }
    }

    /** SC-006, trường hợp nặng nhất: cả 100.000 dòng thuộc một SKU, mỗi phút một phiếu nhập 1 cái. */
    @Test
    void staysUnderOneSecondWithAHundredThousandRows() throws Exception {
        long sku = createSku();
        String prefix = "L" + warehouse + "-";
        transactions.executeWithoutResult(tx -> {
            jdbc.execute("set local session_replication_role = replica");
            jdbc.update("""
                    insert into stock_document (code, kind, reason, warehouse_id, document_date, status, confirmed_by,
                            confirmed_at, created_by, created_at, updated_by, updated_at)
                    select ? || i, 'RECEIPT', 'OPENING', ?, date '2026-01-01', 'CONFIRMED', ?,
                            timestamptz '2026-01-01 00:00:00+07' + i * interval '1 minute', ?, now(), ?, now()
                    from generate_series(1, 100000) i
                    """, prefix, warehouse, staff, staff, staff);
            jdbc.update("""
                    insert into stock_document_line (document_id, sku_id, quantity, position)
                    select id, ?, 1, 0 from stock_document where warehouse_id = ? order by id
                    """, sku, warehouse);
            jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, 100000)", warehouse, sku);
            jdbc.update("""
                    insert into stock_ledger (warehouse_id, sku_id, document_line_id, change, balance_after,
                            confirmed_by, confirmed_at)
                    select ?, ?, l.id, 1, row_number() over (order by d.id), ?, d.confirmed_at
                    from stock_document_line l join stock_document d on d.id = l.document_id
                    where d.warehouse_id = ? order by d.id
                    """, warehouse, sku, staff, warehouse);
        });
        jdbc.execute("analyze stock_ledger, stock_document_line, stock_document");
        found(sku);

        for (Object[] params : new Object[][] {{}, {"page", 4999}, {"from", "2026-01-15", "to", "2026-02-15"},
                {"from", "2026-03-01"}, {"to", "2025-12-31"}}) {
            long start = System.nanoTime();
            found(sku, params);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).as(List.of(params).toString())
                    .isLessThan(Duration.ofSeconds(1));
        }
        JsonNode lastPage = found(sku, "page", 4999);
        assertThat(lastPage.at("/entries/totalElements").asInt()).isEqualTo(100_000);
        assertThat(lastPage.at("/entries/content/19/balanceAfter").asLong()).isEqualTo(100_000);
        assertThat(balances(lastPage)).containsExactly(0L, 100_000L);
    }
}
