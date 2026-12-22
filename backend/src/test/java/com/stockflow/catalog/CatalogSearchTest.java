package com.stockflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** T035: tìm kiếm danh mục (FR-023, SC-004; research R5). Mỗi test dùng một từ riêng để không lẫn dữ liệu. */
class CatalogSearchTest extends CatalogTestBase {

    private String tag;
    private long shoe;
    private long shirt;
    private long black42;
    private long white41;
    private long red;

    @BeforeEach
    void data() throws Exception {
        tag = uniqueWord();
        shoe = newProduct("Giày chạy RunFast " + tag);
        shirt = newProduct("Áo thun " + tag);
        black42 = newSku(shoe, "RUNFAST-DEN-42-" + tag, "Đen, size 42").get("id").asLong();
        white41 = newSku(shoe, "RUNFAST-TRANG-41-" + tag, "Trắng, size 41").get("id").asLong();
        red = newSku(shirt, "TEE-DO-" + tag, "Đỏ, size M").get("id").asLong();
    }

    /** Từ ngẫu nhiên không chứa số và nguyên âm, để không tình cờ khớp "42", "do", "den" trong các test. */
    private static String uniqueWord() {
        StringBuilder word = new StringBuilder();
        for (long n = System.nanoTime() & 0x1FFFFFFFFFFFL; n > 0; n >>= 3) {
            word.append("BHJKQWXZ".charAt((int) (n & 7)));
        }
        return word.toString();
    }

    private JsonNode search(String path, String... params) throws Exception {
        MockHttpServletRequestBuilder req = get(path).with(manager());
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i], params[i + 1]);
        }
        return json(mockMvc.perform(req).andExpect(status().isOk()));
    }

    private static List<Long> ids(JsonNode page) {
        List<Long> ids = new ArrayList<>();
        page.get("content").forEach(n -> ids.add(n.get("id").asLong()));
        return ids;
    }

    @Test
    void skuSearchIgnoresAccentsAndCaseAndNeedsEveryWord() throws Exception {
        assertThat(ids(search("/api/skus", "q", "giay " + tag))).containsExactly(black42, white41);
        assertThat(ids(search("/api/skus", "q", "GIÀY " + tag))).containsExactly(black42, white41);
        assertThat(ids(search("/api/skus", "q", "runfast 42 " + tag))).containsExactly(black42);
        assertThat(ids(search("/api/skus", "q", "RUNF " + tag))).containsExactly(black42, white41);
        assertThat(ids(search("/api/skus", "q", "  đỏ   " + tag.toLowerCase()))).containsExactly(red);
        assertThat(ids(search("/api/skus", "q", "do size " + tag))).containsExactly(red);
        assertThat(ids(search("/api/skus", "q", "runfast aokhongco " + tag))).isEmpty();
    }

    @Test
    void wildcardsAndQuotesAreOrdinaryCharacters() throws Exception {
        assertThat(ids(search("/api/skus", "q", "% " + tag))).isEmpty();
        assertThat(ids(search("/api/skus", "q", "_ " + tag))).isEmpty();
        assertThat(ids(search("/api/skus", "q", "' or 1=1 -- " + tag))).isEmpty();
        assertThat(ids(search("/api/skus", "q", "\\ " + tag))).isEmpty();
    }

    @Test
    void productSearchLooksAtNameAndSkuCode() throws Exception {
        assertThat(ids(search("/api/products", "q", "giay " + tag))).containsExactly(shoe);
        assertThat(ids(search("/api/products", "q", "den-42-" + tag))).containsExactly(shoe);
        assertThat(ids(search("/api/products", "q", tag))).containsExactlyInAnyOrder(shoe, shirt);
        // hai từ phải khớp trên cùng một SKU: không có SKU nào vừa trắng vừa 42
        assertThat(ids(search("/api/products", "q", "trang 42 " + tag))).isEmpty();
        // sản phẩm chưa có SKU vẫn tìm được theo tên
        long empty = newProduct("Mũ " + tag);
        assertThat(ids(search("/api/products", "q", "mu " + tag))).containsExactly(empty);
    }

    @Test
    void filtersByStatusUsableAndProduct() throws Exception {
        mockMvc.perform(post("/api/skus/" + white41 + "/deactivate").with(manager())).andExpect(status().isOk());
        mockMvc.perform(post("/api/products/" + shirt + "/deactivate").with(manager())).andExpect(status().isOk());

        assertThat(ids(search("/api/skus", "q", tag, "status", "INACTIVE"))).containsExactly(white41);
        assertThat(ids(search("/api/skus", "q", tag, "status", "ACTIVE"))).containsExactly(black42, red);
        assertThat(ids(search("/api/skus", "q", tag, "usable", "true"))).containsExactly(black42);
        assertThat(ids(search("/api/skus", "q", tag, "usable", "false"))).containsExactly(white41, red);
        assertThat(ids(search("/api/skus", "productId", String.valueOf(shoe)))).containsExactly(black42, white41);
        assertThat(ids(search("/api/products", "q", tag, "status", "INACTIVE"))).containsExactly(shirt);
        mockMvc.perform(get("/api/skus").with(manager()).param("status", "SAI")).andExpect(status().isBadRequest());
    }

    @Test
    void pagesReportTheRightTotal() throws Exception {
        JsonNode first = search("/api/skus", "q", tag, "size", "2");
        assertThat(ids(first)).containsExactly(black42, white41);
        assertThat(first.get("totalElements").asLong()).isEqualTo(3);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(ids(search("/api/skus", "q", tag, "size", "2", "page", "1"))).containsExactly(red);
        assertThat(search("/api/products", "q", tag, "size", "1").get("totalElements").asLong()).isEqualTo(2);
    }

    /** SC-004: 10.000 SKU, mỗi lần tìm dưới 1 giây. Dữ liệu được xóa sau test để không ảnh hưởng test khác. */
    @Test
    void searchStaysUnderOneSecondWithTenThousandSkus() throws Exception {
        try {
            jdbc.update("""
                    insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                    select ?, 'PERF-' || ? || '-' || lpad(i::text, 5, '0'), 'Màu ' || (i % 50) || ', size ' || (i % 45),
                           'đôi', ?, now(), ?, now()
                    from generate_series(1, 10000) i
                    """, shoe, tag, managerId, managerId);
            for (String q : List.of("giay", "perf " + tag + " 09999", "mau 42 size", "khongcogi")) {
                for (String path : List.of("/api/skus", "/api/products")) {
                    long start = System.nanoTime();
                    search(path, "q", q);
                    assertThat(Duration.ofNanos(System.nanoTime() - start)).as(path + " q=" + q)
                            .isLessThan(Duration.ofSeconds(1));
                }
            }
            assertThat(search("/api/skus", "q", "perf " + tag + " 09999").get("totalElements").asLong()).isEqualTo(1);
        } finally {
            jdbc.update("delete from sku where code like ?", "PERF-" + tag + "-%");
        }
    }
}
