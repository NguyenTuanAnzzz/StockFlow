package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

/** Lớp nền cho test phiếu kho: mỗi test có kho, Nhân viên kho và nhà cung cấp riêng (T015). */
abstract class InventoryTestBase extends IntegrationTestBase {

    static final String DOCUMENTS = "/api/stock-documents";

    @Autowired
    ObjectMapper json;

    @Autowired
    TransactionTemplate transactions;

    long warehouse;
    long staff;
    long supplier;

    @BeforeEach
    void inventoryData() {
        warehouse = createWarehouse("INV");
        staff = createStaff(warehouse);
        supplier = jdbc.queryForObject("""
                insert into supplier (name, phone, created_by, created_at, updated_by, updated_at)
                values ('NCC test', '0912345678', ?, now(), ?, now()) returning id
                """, Long.class, adminId(), adminId());
    }

    /**
     * Mọi test dùng chung một database và có test đọc danh sách kho theo trang, nên kho tạo ở đây phải dọn đi. Thẻ kho
     * không cho xóa, vì vậy tạm tắt trigger, chỉ trong transaction này của database test.
     */
    @AfterEach
    void removeInventoryData() {
        transactions.executeWithoutResult(tx -> {
            jdbc.execute("set local session_replication_role = replica");
            String mine = "(select id from warehouse where code like 'INV%')";
            jdbc.update("delete from stock_ledger where warehouse_id in " + mine);
            jdbc.update("delete from stock where warehouse_id in " + mine);
            jdbc.update("delete from stock_document_line where document_id in "
                    + "(select id from stock_document where warehouse_id in " + mine + ")");
            jdbc.update("delete from stock_document where warehouse_id in " + mine);
            jdbc.update("delete from warehouse_assignment where warehouse_id in " + mine);
            jdbc.update("delete from warehouse where code like 'INV%'");
        });
    }

    long createStaff(long warehouseId) {
        long id = createUser(uniqueEmail("inv-staff"), DEFAULT_PASSWORD, "STAFF");
        assignToWarehouse(warehouseId, id);
        return id;
    }

    /** SKU mới, mỗi SKU một sản phẩm riêng để ngừng sản phẩm không ảnh hưởng SKU khác. */
    long createSku() {
        long product = jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values ('Sản phẩm test', ?, now(), ?, now()) returning id
                """, Long.class, adminId(), adminId());
        return jdbc.queryForObject("""
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Đen', 'đôi', ?, now(), ?, now()) returning id
                """, Long.class, product, uniqueCode("INV"), adminId(), adminId());
    }

    static String uniqueCode(String prefix) {
        return prefix + "-" + Long.toString(System.nanoTime(), 36).toUpperCase();
    }

    String skuCode(long sku) {
        return jdbc.queryForObject("select code from sku where id = ?", String.class, sku);
    }

    RequestPostProcessor asStaff() {
        return asRole(staff, "STAFF");
    }

    static Map<String, Object> line(long sku, Object quantity) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("skuId", sku);
        line.put("quantity", quantity);
        return line;
    }

    @SafeVarargs
    final Map<String, Object> receipt(Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kind", "RECEIPT");
        body.put("reason", "SUPPLIER");
        body.put("warehouseId", warehouse);
        body.put("supplierId", supplier);
        body.put("lines", List.of(lines));
        return body;
    }

    @SafeVarargs
    final Map<String, Object> opening(Map<String, Object>... lines) {
        Map<String, Object> body = receipt(lines);
        body.put("reason", "OPENING");
        body.remove("supplierId");
        return body;
    }

    @SafeVarargs
    final Map<String, Object> issue(Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kind", "ISSUE");
        body.put("reason", "CUSTOMER");
        body.put("warehouseId", warehouse);
        body.put("lines", List.of(lines));
        return body;
    }

    /** Body PATCH giữ nguyên mọi thứ của phiếu, chỉ thay dòng hàng. */
    @SafeVarargs
    final Map<String, Object> patch(JsonNode document, Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("reason", document.get("reason").asText());
        body.put("supplierId", document.get("supplier").isNull() ? null : document.at("/supplier/id").asLong());
        body.put("documentDate", document.get("documentDate").asText());
        body.put("note", document.get("note").isNull() ? null : document.get("note").asText());
        body.put("lines", List.of(lines));
        body.put("version", document.get("version").asLong());
        return body;
    }

    ResultActions send(HttpMethod method, String path, Object body, RequestPostProcessor who) throws Exception {
        MockHttpServletRequestBuilder req = request(method, path).with(who);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mockMvc.perform(req);
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    JsonNode create(Map<String, Object> body) throws Exception {
        return read(send(HttpMethod.POST, DOCUMENTS, body, asStaff()).andExpect(status().isCreated()));
    }

    static String path(JsonNode document) {
        return DOCUMENTS + "/" + document.get("id").asLong();
    }

    ResultActions update(JsonNode document, Map<String, Object> body) throws Exception {
        return send(HttpMethod.PATCH, path(document), body, asStaff());
    }

    ResultActions confirm(JsonNode document) throws Exception {
        return send(HttpMethod.POST, path(document) + "/confirm",
                Map.of("version", document.get("version").asLong()), asStaff());
    }

    JsonNode createConfirmed(Map<String, Object> body) throws Exception {
        return read(confirm(create(body)).andExpect(status().isOk()));
    }

    JsonNode reload(JsonNode document) throws Exception {
        return read(send(HttpMethod.GET, path(document), null, asStaff()).andExpect(status().isOk()));
    }

    /** null nghĩa là SKU chưa từng có biến động ở kho. */
    Long quantity(long sku) {
        List<Long> rows = jdbc.queryForList("select quantity from stock where warehouse_id = ? and sku_id = ?",
                Long.class, warehouse, sku);
        return rows.isEmpty() ? null : rows.get(0);
    }

    int ledgerCount(long sku) {
        return jdbc.queryForObject("select count(*) from stock_ledger where warehouse_id = ? and sku_id = ?",
                Integer.class, warehouse, sku);
    }

    /** FR-033: mỗi dòng nối tiếp dòng trước, dòng cuối bằng tồn hiện tại. */
    void assertLedgerMatchesStock(long sku) {
        long balance = 0;
        Instant previous = Instant.EPOCH;
        for (Map<String, Object> row : jdbc.queryForList("""
                select change, balance_after, confirmed_at from stock_ledger
                where warehouse_id = ? and sku_id = ? order by id
                """, warehouse, sku)) {
            balance += ((Number) row.get("change")).longValue();
            assertThat(((Number) row.get("balance_after")).longValue()).isEqualTo(balance);
            Instant at = ((Timestamp) row.get("confirmed_at")).toInstant();
            assertThat(at).isAfterOrEqualTo(previous);
            previous = at;
        }
        assertThat(quantity(sku)).isEqualTo(balance);
    }

    /** Chạy các việc cùng một lúc và trả kết quả theo đúng thứ tự truyền vào. */
    @SafeVarargs
    static <T> List<T> together(Callable<T>... tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.length);
        CyclicBarrier start = new CyclicBarrier(tasks.length);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return task.call();
                }));
            }
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    static int statusOf(ResultActions result) {
        return result.andReturn().getResponse().getStatus();
    }
}
