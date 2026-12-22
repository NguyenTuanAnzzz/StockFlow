package com.stockflow.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.support.IntegrationTestBase;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * T066, T056 (constitution IV): /v3/api-docs phải khớp cả hai chiều với bảng endpoint của mọi file contract.
 * Tính năng sau thêm file contract thì thêm vào đây.
 */
class OpenApiContractTest extends IntegrationTestBase {

    private static final Path CONTRACT = Path.of("..", "specs", "001-auth-rbac", "contracts", "auth-api.md");
    private static final Path CONTRACT_WAREHOUSE = Path.of("..", "specs", "002-warehouse-catalog", "contracts",
            "warehouse-catalog-api.md");
    private static final Path CONTRACT_INVENTORY = Path.of("..", "specs", "003-receipts-issues-ledger", "contracts",
            "stock-documents-api.md");
    private static final Path CONTRACT_TRANSFER = Path.of("..", "specs", "004-warehouse-transfers", "contracts",
            "stock-transfers-api.md");
    private static final Pattern ROW = Pattern.compile("^\\| (GET|POST|PATCH|PUT|DELETE) \\| `([^`]+)`");

    @Autowired
    ObjectMapper objectMapper;

    private JsonNode docs;

    @BeforeEach
    void loadDocs() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        docs = objectMapper.readTree(body);
    }

    private static Set<String> contractEndpoints() throws Exception {
        return contractEndpoints(CONTRACT);
    }

    private static Set<String> contractEndpoints(Path file) throws Exception {
        Set<String> endpoints = new TreeSet<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            Matcher m = ROW.matcher(line);
            if (m.find()) {
                endpoints.add(m.group(1) + " " + m.group(2));
            }
        }
        return endpoints;
    }

    private Set<String> documentedEndpoints() {
        Set<String> endpoints = new TreeSet<>();
        Iterator<Map.Entry<String, JsonNode>> paths = docs.get("paths").fields();
        while (paths.hasNext()) {
            Map.Entry<String, JsonNode> path = paths.next();
            if (path.getKey().startsWith("/api/test/")) {
                continue; // controller chỉ có trong thư mục test, không có ở bản chạy thật
            }
            path.getValue().fieldNames().forEachRemaining(method -> endpoints.add(method.toUpperCase() + " " + path.getKey()));
        }
        return endpoints;
    }

    @Test
    void apiDocsListExactlyTheContractEndpoints() throws Exception {
        Set<String> contract = contractEndpoints();
        Set<String> warehouseContract = contractEndpoints(CONTRACT_WAREHOUSE);
        assertThat(contract).as("đọc được bảng endpoint trong contract").hasSizeGreaterThanOrEqualTo(15);
        assertThat(warehouseContract).as("đọc được bảng endpoint contract tính năng 2").hasSize(30);

        Set<String> inventoryContract = contractEndpoints(CONTRACT_INVENTORY);
        assertThat(inventoryContract).as("đọc được bảng endpoint contract tính năng 3").hasSize(10);

        Set<String> all = new TreeSet<>(contract);
        all.addAll(warehouseContract);
        all.addAll(inventoryContract);
        assertThat(documentedEndpoints()).as("endpoint của tính năng 1, 2, 3 có đủ").containsAll(all);

        Set<String> transferContract = contractEndpoints(CONTRACT_TRANSFER);
        assertThat(transferContract).as("đọc được bảng endpoint contract tính năng 4").hasSize(11);
        all.addAll(transferContract);
        // T050 siết lại thành bằng nhau khi tính năng 4 có đủ 11 endpoint
        assertThat(all).as("mọi endpoint đều có trong contract").containsAll(documentedEndpoints());
    }

    @Test
    void cookieEndpointsNeedNoBearerAndTheRestDo() {
        assertThat(docs.at("/components/securitySchemes/bearer-jwt/scheme").asText()).isEqualTo("bearer");
        for (String path : new String[] {"/api/auth/login", "/api/auth/refresh", "/api/auth/logout"}) {
            assertThat(docs.at("/paths/" + escape(path) + "/post/security").isEmpty()).as(path).isTrue();
        }
        assertThat(docs.at("/paths/" + escape("/api/auth/csrf") + "/get/security").isEmpty()).isTrue();
        assertThat(docs.at("/paths/" + escape("/api/auth/logout-all") + "/post/security").isMissingNode()).isTrue();
        assertThat(docs.at("/security/0/bearer-jwt").isArray()).isTrue();
    }

    @Test
    void descriptionListsEveryErrorCode() {
        String description = docs.at("/info/description").asText();
        for (ErrorCode code : ErrorCode.values()) {
            assertThat(description).contains("`" + code.name() + "`");
        }
    }

    /** JSON Pointer: "/" trong tên path phải viết thành "~1". */
    private static String escape(String path) {
        return path.replace("~", "~0").replace("/", "~1");
    }
}
