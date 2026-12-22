package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** T031: xem tồn kho trong phạm vi của mình (US3, FR-030, FR-034, FR-035, SC-006). */
class StockApiTest extends InventoryTestBase {

    private static final String STOCK = "/api/stock";
    private static final long MISSING = 999_999_999L;

    /** @param params các cặp tên, giá trị; một tên lặp lại được */
    private ResultActions stock(RequestPostProcessor who, Object... params) throws Exception {
        MockHttpServletRequestBuilder req = get(STOCK).with(who);
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i].toString(), params[i + 1].toString());
        }
        return mockMvc.perform(req);
    }

    private JsonNode found(RequestPostProcessor who, Object... params) throws Exception {
        return read(stock(who, params).andExpect(status().isOk()));
    }

    /** Mỗi dòng viết thành "mã kho/mã SKU=số tồn", giữ thứ tự server trả về. */
    private static List<String> rows(JsonNode page) {
        List<String> rows = new ArrayList<>();
        page.get("content").forEach(row -> rows.add(row.at("/warehouse/code").asText() + "/"
                + row.get("skuCode").asText() + "=" + row.get("quantity").asLong()));
        return rows;
    }

    private static List<Long> skuIds(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("content").forEach(row -> ids.add(row.get("skuId").asLong()));
        return ids;
    }

    private String warehouseCode(long id) {
        return jdbc.queryForObject("select code from warehouse where id = ?", String.class, id);
    }

    private long namedSku(String product, String codePrefix, String variant) {
        long sku = createSku();
        jdbc.update("update product set name = ? where id = (select product_id from sku where id = ?)", product, sku);
        jdbc.update("update sku set code = ?, variant = ? where id = ?", uniqueCode(codePrefix), variant, sku);
        return sku;
    }

    private void putStock(long warehouseId, long sku, long quantity) {
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, ?)", warehouseId, sku, quantity);
    }

    private JsonNode refusal(ResultActions result) throws Exception {
        ObjectNode body = (ObjectNode) read(result.andExpect(status().isForbidden()));
        body.remove(List.of("timestamp", "path"));
        return body;
    }

    @Test
    void showsWhatConfirmedDocumentsAddedUp() throws Exception {
        long a = createSku();
        long b = createSku();
        long onlyDraft = createSku();
        createConfirmed(receipt(line(a, 20), line(b, 3)));
        createConfirmed(receipt(line(a, 5)));
        create(receipt(line(onlyDraft, 9)));

        JsonNode page = found(asStaff());

        assertThat(page.get("totalElements").asInt()).isEqualTo(2);
        JsonNode row = page.at("/content/0");
        assertThat(row.get("skuId").asLong()).isEqualTo(a);
        assertThat(row.get("skuCode").asText()).isEqualTo(skuCode(a));
        assertThat(row.get("productName").asText()).isEqualTo("Sản phẩm test");
        assertThat(row.get("variant").asText()).isEqualTo("Đen");
        assertThat(row.get("unit").asText()).isEqualTo("đôi");
        assertThat(row.get("usable").asBoolean()).isTrue();
        assertThat(row.get("quantity").asLong()).isEqualTo(25);
        assertThat(row.at("/warehouse/id").asLong()).isEqualTo(warehouse);
        assertThat(row.at("/warehouse/code").asText()).isEqualTo(warehouseCode(warehouse));
        assertThat(row.at("/warehouse/name").isTextual()).isTrue();
        assertThat(page.at("/content/1/quantity").asLong()).isEqualTo(3);
    }

    @Test
    void aSkuThatRanOutStaysAndAStoppedSkuIsMarked() throws Exception {
        long empty = createSku();
        long stopped = createSku();
        putStock(warehouse, empty, 0);
        putStock(warehouse, stopped, 4);
        jdbc.update("update product set status = 'INACTIVE' where id = (select product_id from sku where id = ?)",
                stopped);

        JsonNode page = found(asStaff());

        assertThat(skuIds(page)).containsExactly(empty, stopped);
        assertThat(page.at("/content/0/quantity").asLong()).isZero();
        assertThat(page.at("/content/1/usable").asBoolean()).isFalse();
    }

    @Test
    void peopleSeeOnlyTheirWarehousesAndAdminSeesAll() throws Exception {
        long second = createWarehouse("INV5");
        long third = createWarehouse("INV6");
        long sku = createSku();
        putStock(warehouse, sku, 1);
        putStock(second, sku, 2);
        putStock(third, sku, 3);
        long manager = createUser(uniqueEmail("inv-manager"), DEFAULT_PASSWORD, "MANAGER");
        assignToWarehouse(warehouse, manager);
        assignToWarehouse(second, manager);
        String code = skuCode(sku);

        assertThat(rows(found(asStaff(), "skuId", sku))).containsExactly(warehouseCode(warehouse) + "/" + code + "=1");
        assertThat(rows(found(asRole(manager, "MANAGER"), "skuId", sku))).containsExactlyInAnyOrder(
                warehouseCode(warehouse) + "/" + code + "=1", warehouseCode(second) + "/" + code + "=2");
        assertThat(found(asAdmin(), "skuId", sku).get("totalElements").asInt()).isEqualTo(3);

        long unassigned = createUser(uniqueEmail("inv-new"), DEFAULT_PASSWORD, "STAFF");
        assertThat(found(asRole(unassigned, "STAFF")).get("totalElements").asInt()).isZero();
    }

    @Test
    void outsidersCannotTellAMissingWarehouseFromAnothers() throws Exception {
        long elsewhere = createWarehouse("INV5");
        long manager = createUser(uniqueEmail("inv-manager"), DEFAULT_PASSWORD, "MANAGER");
        for (RequestPostProcessor who : List.of(asStaff(), asRole(manager, "MANAGER"))) {
            JsonNode existing = refusal(stock(who, "warehouseId", elsewhere));
            assertThat(existing.get("code").asText()).isEqualTo("FORBIDDEN");
            assertThat(refusal(stock(who, "warehouseId", MISSING))).isEqualTo(existing);
        }
        stock(asAdmin(), "warehouseId", MISSING).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WAREHOUSE_NOT_FOUND"));
        assertThat(found(asAdmin(), "warehouseId", elsewhere).get("totalElements").asInt()).isZero();
    }

    @Test
    void searchesLikeTheCatalogAndFilters() throws Exception {
        long black42 = namedSku("Giày chạy RunFast", "RUNFAST-DEN", "Đen, 42");
        long black43 = namedSku("Giày chạy RunFast", "RUNFAST-DEN", "Đen, 43");
        long shirt = namedSku("Áo thun", "AOTHUN", "Trắng, cỡ L");
        for (long sku : new long[] {black42, black43, shirt}) {
            putStock(warehouse, sku, 1);
        }
        long second = createWarehouse("INV5");
        assignToWarehouse(second, staff);
        putStock(second, shirt, 7);

        assertThat(skuIds(found(asStaff(), "q", "runfast 42"))).contains(black42);
        assertThat(skuIds(found(asStaff(), "q", "giay"))).containsExactlyInAnyOrder(black42, black43);
        assertThat(skuIds(found(asStaff(), "q", "ao trang"))).containsExactly(shirt, shirt);
        assertThat(skuIds(found(asStaff(), "q", "ao", "warehouseId", second))).containsExactly(shirt);
        assertThat(skuIds(found(asStaff(), "q", "%"))).isEmpty();
        assertThat(skuIds(found(asStaff(), "warehouseId", warehouse, "skuId", black42, "skuId", shirt)))
                .containsExactlyInAnyOrder(black42, shirt);
    }

    @Test
    void sortsBySkuThenWarehouseAndPages() throws Exception {
        long second = createWarehouse("INV5");
        assignToWarehouse(second, staff);
        List<String> expected = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            long sku = namedSku("Hàng", "SORT" + i, "Đen");
            putStock(second, sku, 2);
            putStock(warehouse, sku, 1);
            List<String> both = new ArrayList<>(List.of(warehouseCode(warehouse) + "/" + skuCode(sku) + "=1",
                    warehouseCode(second) + "/" + skuCode(sku) + "=2"));
            both.sort(null);
            expected.addAll(both);
        }

        JsonNode first = found(asStaff(), "size", 4);
        JsonNode last = found(asStaff(), "size", 4, "page", 1);

        assertThat(first.get("totalElements").asInt()).isEqualTo(6);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        List<String> all = new ArrayList<>(rows(first));
        all.addAll(rows(last));
        assertThat(all).isEqualTo(expected);
    }

    @Test
    void atMostTwoHundredSkusPerRequest() throws Exception {
        Object[] ids = LongStream.rangeClosed(1, 200).boxed().flatMap(i -> List.<Object>of("skuId", MISSING + i).stream())
                .toArray();
        assertThat(found(asStaff(), ids).get("totalElements").asInt()).isZero();

        Object[] tooMany = new Object[402];
        System.arraycopy(ids, 0, tooMany, 0, 400);
        tooMany[400] = "skuId";
        tooMany[401] = MISSING;
        stock(asStaff(), tooMany).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("skuId"));
        stock(asStaff(), "warehouseId", "abc").andExpect(status().isBadRequest());
    }

    @Test
    void nobodyCanEditStockDirectly() throws Exception {
        for (HttpMethod method : List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE)) {
            for (RequestPostProcessor who : List.of(asStaff(), asRole(staff, "MANAGER"), asAdmin())) {
                mockMvc.perform(request(method, STOCK).with(who).contentType(MediaType.APPLICATION_JSON).content("{}"))
                        .andExpect(status().isMethodNotAllowed());
            }
        }
    }

    /** SC-006. Kho được dọn sau test; SKU cũng phải xóa để không làm chậm test khác dùng chung database. */
    @Test
    void staysUnderOneSecondWithTenThousandRows() throws Exception {
        long product = jdbc.queryForObject("select product_id from sku where id = ?", Long.class,
                namedSku("Giày hiệu năng", "PERFSTOCK", "Đen"));
        String like = "STK" + warehouse + "-%";
        try {
            jdbc.update("""
                    insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                    select ?, 'STK' || ? || '-' || lpad(i::text, 5, '0'), 'Màu ' || (i % 50), 'đôi', ?, now(), ?, now()
                    from generate_series(1, 10000) i
                    """, product, warehouse, staff, staff);
            jdbc.update("insert into stock (warehouse_id, sku_id, quantity) select ?, id, 5 from sku where code like ?",
                    warehouse, like);
            found(asStaff());

            for (Object[] params : new Object[][] {{}, {"page", 499}, {"q", "giay mau 42"}, {"q", "khongcogi"},
                    {"warehouseId", warehouse, "q", "stk" + warehouse + "-09999"}}) {
                long start = System.nanoTime();
                found(asStaff(), params);
                assertThat(Duration.ofNanos(System.nanoTime() - start)).as(List.of(params).toString())
                        .isLessThan(Duration.ofSeconds(1));
            }
            assertThat(found(asStaff()).get("totalElements").asInt()).isEqualTo(10_000);
        } finally {
            jdbc.update("delete from stock where warehouse_id = ?", warehouse);
            jdbc.update("delete from sku where code like ?", like);
        }
    }
}
