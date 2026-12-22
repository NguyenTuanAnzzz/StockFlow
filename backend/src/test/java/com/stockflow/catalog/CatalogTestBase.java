package com.stockflow.catalog;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Phần dùng chung của test danh mục. Quản lý kho ở đây chưa được phân kho nào (clarify Q1). */
abstract class CatalogTestBase extends IntegrationTestBase {

    @Autowired
    protected ObjectMapper objectMapper;

    protected long managerId;

    @BeforeEach
    void createManager() {
        managerId = createUser(uniqueEmail("catalog-manager"), DEFAULT_PASSWORD, "MANAGER");
    }

    protected RequestPostProcessor manager() {
        return asRole(managerId, "MANAGER");
    }

    /** Mã duy nhất, chữ hoa, tối đa 40 ký tự. */
    protected static String uniqueCode(String prefix) {
        return prefix + "-" + Long.toString(System.nanoTime(), 36).toUpperCase();
    }

    protected ResultActions postJson(String path, Map<String, ?> body) throws Exception {
        return mockMvc.perform(post(path).with(manager()).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    protected ResultActions patchJson(String path, Map<String, ?> body) throws Exception {
        return mockMvc.perform(patch(path).with(manager()).contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    protected JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    protected long newProduct(String name) throws Exception {
        return json(postJson("/api/products", Map.of("name", name)).andExpect(status().isCreated()))
                .get("id").asLong();
    }

    protected JsonNode newSku(long productId, String code, String variant) throws Exception {
        return json(postJson("/api/products/" + productId + "/skus", skuBody(code, variant, "đôi", null))
                .andExpect(status().isCreated()));
    }

    protected static Map<String, Object> skuBody(String code, String variant, String unit, Long version) {
        Map<String, Object> body = new HashMap<>();
        body.put("code", code);
        body.put("variant", variant);
        body.put("unit", unit);
        if (version != null) {
            body.put("version", version);
        }
        return body;
    }
}
