package com.stockflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** T034: SKU (US3, FR-016 đến FR-021, FR-028, SC-005; research R3, R4, R6). */
class SkuApiTest extends CatalogTestBase {

    @Autowired
    TestSkuUsageCheck usage;

    @Test
    void createStoresUppercaseCode() throws Exception {
        long product = newProduct("Giày chạy RunFast");
        String code = uniqueCode("RUN");
        postJson("/api/products/" + product + "/skus",
                skuBody("  " + code.toLowerCase() + " ", " Đen, size 42 ", " đôi ", null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.variant").value("Đen, size 42"))
                .andExpect(jsonPath("$.unit").value("đôi"))
                .andExpect(jsonPath("$.productId").value(product))
                .andExpect(jsonPath("$.productName").value("Giày chạy RunFast"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.usable").value(true))
                .andExpect(jsonPath("$.used").value(false))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdBy.id").value(managerId));
    }

    @Test
    void invalidInputPointsAtTheField() throws Exception {
        String path = "/api/products/" + newProduct("SP") + "/skus";
        for (String bad : List.of("AB", "CÓ-DẤU", "A B C", "A".repeat(41))) {
            postJson(path, skuBody(bad, "Đen", "đôi", null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
        }
        postJson(path, skuBody(uniqueCode("V"), "x".repeat(101), "đôi", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("variant"));
        postJson(path, skuBody(uniqueCode("U"), "Đen", " ", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("unit"));
        postJson(path, skuBody(uniqueCode("U"), "Đen", "x".repeat(21), null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("unit"));
    }

    @Test
    void codeIsUniqueAcrossProductsIgnoringCase() throws Exception {
        String code = uniqueCode("DUP");
        newSku(newProduct("SP 1"), code, "Đen");
        long other = newProduct("SP 2");
        postJson("/api/products/" + other + "/skus", skuBody(code.toLowerCase(), "Đỏ", "đôi", null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_CODE_TAKEN"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("code"));

        long sku = newSku(other, uniqueCode("OK"), "Đỏ").get("id").asLong();
        patchJson("/api/skus/" + sku, skuBody(code, "Đỏ", "đôi", 0L))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_CODE_TAKEN"));
    }

    @Test
    void concurrentCreatesWithSameCodeLetExactlyOneWin() throws Exception {
        // hai sản phẩm khác nhau, để khóa dòng sản phẩm không che mất ràng buộc duy nhất ở database
        String first = "/api/products/" + newProduct("Song song 1") + "/skus";
        String second = "/api/products/" + newProduct("Song song 2") + "/skus";
        Map<String, Object> body = skuBody(uniqueCode("RACE"), "Đen", "đôi", null);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (String path : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return postJson(path, body).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void updateNeverMovesSkuToAnotherProduct() throws Exception {
        long product = newProduct("SP gốc");
        long other = newProduct("SP khác");
        long id = newSku(product, uniqueCode("MV"), "Đen").get("id").asLong();
        String newCode = uniqueCode("MV2");
        Map<String, Object> body = skuBody(newCode, "Đen nhám", "chiếc", 0L);
        body.put("productId", other);
        patchJson("/api/skus/" + id, body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(product))
                .andExpect(jsonPath("$.code").value(newCode))
                .andExpect(jsonPath("$.unit").value("chiếc"))
                .andExpect(jsonPath("$.version").value(1));
        patchJson("/api/skus/" + id, skuBody(newCode, "Bản cũ", "chiếc", 0L))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
    }

    @Test
    void usedSkuKeepsCodeAndUnitAndCannotBeDeleted() throws Exception {
        String code = uniqueCode("USED");
        long id = newSku(newProduct("SP đã nhập"), code, "Đen").get("id").asLong();
        usage.markUsed(id);
        String path = "/api/skus/" + id;

        mockMvc.perform(get(path).with(manager())).andExpect(jsonPath("$.used").value(true));
        patchJson(path, skuBody(uniqueCode("NEW"), "Đen", "đôi", 0L))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_IN_USE"));
        patchJson(path, skuBody(code, "Đen", "chiếc", 0L))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_IN_USE"));
        // cùng mã (kể cả gõ thường), cùng đơn vị tính: được; đổi mô tả biến thể: được
        patchJson(path, skuBody(code.toLowerCase(), "Đen nhám", "đôi", 0L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variant").value("Đen nhám"));
        mockMvc.perform(delete(path).with(manager()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SKU_IN_USE"));
    }

    @Test
    void deletedCodeCanBeUsedAgain() throws Exception {
        long product = newProduct("SP tạo lại");
        String code = uniqueCode("AGAIN");
        long id = newSku(product, code, "Đen").get("id").asLong();
        mockMvc.perform(delete("/api/skus/" + id).with(manager())).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/skus/" + id).with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SKU_NOT_FOUND"));
        newSku(product, code, "Đen");
    }

    @Test
    void deactivateAndActivateAreIdempotent() throws Exception {
        long id = newSku(newProduct("SP trạng thái"), uniqueCode("ST"), "Đen").get("id").asLong();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/skus/" + id + "/deactivate").with(manager()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("INACTIVE"))
                    .andExpect(jsonPath("$.usable").value(false))
                    .andExpect(jsonPath("$.version").value(1));
        }
        mockMvc.perform(post("/api/skus/" + id + "/activate").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usable").value(true))
                .andExpect(jsonPath("$.version").value(2));
    }
}
