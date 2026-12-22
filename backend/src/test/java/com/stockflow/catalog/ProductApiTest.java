package com.stockflow.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** T033: sản phẩm (US3, FR-015, FR-020, FR-021, FR-027, FR-028; contract "Sản phẩm và SKU"). */
class ProductApiTest extends CatalogTestBase {

    @Test
    void managerWithoutAnyWarehouseCreatesProduct() throws Exception {
        postJson("/api/products", Map.of("name", "  Giày chạy RunFast  ", "description", "   "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Giày chạy RunFast"))
                .andExpect(jsonPath("$.description").isEmpty())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.skuCount").value(0))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdBy.id").value(managerId))
                .andExpect(jsonPath("$.updatedBy.id").value(managerId))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.skus").doesNotExist());
    }

    @Test
    void invalidInputPointsAtTheField() throws Exception {
        postJson("/api/products", Map.of("name", "  "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        postJson("/api/products", Map.of("name", "a".repeat(151)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        postJson("/api/products", Map.of("name", "a".repeat(150), "description", "b".repeat(1001)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("description"));
        postJson("/api/products", Map.of("name", "a".repeat(150), "description", "b".repeat(1000)))
                .andExpect(status().isCreated());
    }

    @Test
    void updateBumpsVersionAndOldVersionIsStale() throws Exception {
        long id = newProduct("Áo thun");
        patchJson("/api/products/" + id, Map.of("name", "Áo thun cổ tròn", "description", "Cotton", "version", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Áo thun cổ tròn"))
                .andExpect(jsonPath("$.description").value("Cotton"))
                .andExpect(jsonPath("$.version").value(1));
        patchJson("/api/products/" + id, Map.of("name", "Ghi đè", "version", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
        patchJson("/api/products/" + id, Map.of("name", "Thiếu version"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        mockMvc.perform(get("/api/products/" + id).with(manager()))
                .andExpect(jsonPath("$.name").value("Áo thun cổ tròn"));
    }

    @Test
    void onlyProductWithoutSkusCanBeDeleted() throws Exception {
        long id = newProduct("Sản phẩm xóa thử");
        long skuId = newSku(id, uniqueCode("DEL"), "Đỏ").get("id").asLong();
        mockMvc.perform(delete("/api/products/" + id).with(manager()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PRODUCT_HAS_SKUS"));

        mockMvc.perform(delete("/api/skus/" + skuId).with(manager())).andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/products/" + id).with(manager())).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/products/" + id).with(manager()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void productStatusDecidesWhetherItsSkusAreUsable() throws Exception {
        long id = newProduct("Giày theo mùa");
        long skuId = newSku(id, uniqueCode("USE"), "Size 40").get("id").asLong();

        mockMvc.perform(post("/api/products/" + id + "/deactivate").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"))
                .andExpect(jsonPath("$.version").value(1));
        // lần hai giữ nguyên
        mockMvc.perform(post("/api/products/" + id + "/deactivate").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(get("/api/skus/" + skuId).with(manager()))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.usable").value(false));

        mockMvc.perform(post("/api/products/" + id + "/activate").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(get("/api/skus/" + skuId).with(manager())).andExpect(jsonPath("$.usable").value(true));
    }

    @Test
    void detailContainsSkusSortedByCode() throws Exception {
        long id = newProduct("Giày có hai SKU");
        String b = uniqueCode("B");
        String a = uniqueCode("A");
        newSku(id, b, "Đen");
        newSku(id, a, "Trắng");
        mockMvc.perform(get("/api/products/" + id).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skuCount").value(2))
                .andExpect(jsonPath("$.skus.length()").value(2))
                .andExpect(jsonPath("$.skus[0].code").value(a))
                .andExpect(jsonPath("$.skus[1].code").value(b))
                .andExpect(jsonPath("$.skus[0].productName").value("Giày có hai SKU"));
    }

    @Test
    void missingProductIsNotFoundEverywhere() throws Exception {
        String path = "/api/products/999999999";
        mockMvc.perform(delete(path).with(manager())).andExpect(status().isNotFound());
        mockMvc.perform(post(path + "/deactivate").with(manager())).andExpect(status().isNotFound());
        mockMvc.perform(post(path + "/activate").with(manager())).andExpect(status().isNotFound());
        patchJson(path, Map.of("name", "X", "version", 0)).andExpect(status().isNotFound());
        postJson(path + "/skus", skuBody(uniqueCode("NO"), "Đen", "đôi", null))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }
}
