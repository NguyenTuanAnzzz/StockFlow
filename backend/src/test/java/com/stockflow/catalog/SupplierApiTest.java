package com.stockflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** T047: nhà cung cấp (US4, FR-024 đến FR-028; contract "Nhà cung cấp"). */
class SupplierApiTest extends CatalogTestBase {

    private static final String PATH = "/api/suppliers";

    private long newSupplier(String name, String phone) throws Exception {
        return json(postJson(PATH, Map.of("name", name, "phone", phone)).andExpect(status().isCreated()))
                .get("id").asLong();
    }

    private List<Long> search(String... params) throws Exception {
        MockHttpServletRequestBuilder req = get(PATH).with(manager()).param("size", "100");
        for (int i = 0; i < params.length; i += 2) {
            req.param(params[i], params[i + 1]);
        }
        JsonNode page = json(mockMvc.perform(req).andExpect(status().isOk()));
        List<Long> ids = new ArrayList<>();
        page.get("content").forEach(n -> ids.add(n.get("id").asLong()));
        return ids;
    }

    /** Từ ngẫu nhiên không có chữ số, để tìm theo tên không tình cờ khớp số điện thoại. */
    private static String uniqueWord() {
        StringBuilder word = new StringBuilder();
        for (long n = System.nanoTime(); n > 0; n >>= 3) {
            word.append("BHJKQWXZ".charAt((int) (n & 7)));
        }
        return word.toString();
    }

    /** 9 chữ số cuối thay đổi theo thời gian, để số không trùng với test khác. */
    private static String uniqueDigits() {
        return String.format("%09d", System.nanoTime() / 100 % 1_000_000_000L);
    }

    @Test
    void managerCreatesSupplierAndPhoneIsKeptAsTyped() throws Exception {
        long id = json(postJson(PATH, Map.of("name", "  Công ty Giày Việt  ", "phone", " +84 912.345-678 ",
                "address", "   "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Công ty Giày Việt"))
                .andExpect(jsonPath("$.phone").value("+84 912.345-678"))
                .andExpect(jsonPath("$.address").isEmpty())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdBy.id").value(managerId))
                .andExpect(jsonPath("$.updatedBy.id").value(managerId))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.phoneDigits").doesNotExist())).get("id").asLong();
        mockMvc.perform(get(PATH + "/" + id).with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+84 912.345-678"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "0912 abc", "0912 abc 345 678", "1234567", "1234567890123456", "84+912345678",
            "++84912345678", "0912/345/678", "(028)38123456", ". - . - . -"})
    void invalidPhoneIsReportedOnceAtThePhoneField(String phone) throws Exception {
        for (var result : List.of(
                postJson(PATH, Map.of("name", "NCC", "phone", phone)),
                patchJson(PATH + "/1", Map.of("name", "NCC", "phone", phone, "version", 0)))) {
            result.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.fieldErrors.length()").value(1))
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345678", "123456789012345", "028 3812 3456", "0912.345.678", "+84-912-345-678"})
    void phoneWithEightToFifteenDigitsIsAccepted(String phone) throws Exception {
        postJson(PATH, Map.of("name", "NCC số hợp lệ", "phone", phone)).andExpect(status().isCreated());
    }

    @Test
    void otherInvalidInputPointsAtTheField() throws Exception {
        postJson(PATH, Map.of("name", "NCC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
        // đủ 9 chữ số nhưng ký tự phân cách làm chuỗi dài quá cột phone
        postJson(PATH, Map.of("name", "NCC", "phone", "012345678" + " ".repeat(22) + "9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
        postJson(PATH, Map.of("name", "  ", "phone", "0912345678"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        postJson(PATH, Map.of("name", "a".repeat(151), "phone", "0912345678"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
        postJson(PATH, Map.of("name", "a".repeat(150), "phone", "0912345678", "address", "b".repeat(256)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("address"));
        postJson(PATH, Map.of("name", "a".repeat(150), "phone", "0912345678", "address", "b".repeat(255)))
                .andExpect(status().isCreated());
    }

    @Test
    void phoneIsFoundHoweverItIsWritten() throws Exception {
        String d = uniqueDigits();
        long id = newSupplier("NCC tìm theo số",
                "0" + d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6));
        assertThat(search("q", "0" + d)).contains(id);
        assertThat(search("q", "0" + d.substring(0, 6))).contains(id);
        assertThat(search("q", "0" + d.substring(0, 3) + " " + d.substring(3))).contains(id);
        assertThat(search("q", d.substring(0, 5) + "-" + d.substring(5))).contains(id);
        assertThat(search("q", "0" + d + "0")).doesNotContain(id);
    }

    @Test
    void nameIsFoundWithoutAccentsAndNeedsEveryWord() throws Exception {
        String tag = uniqueWord();
        long shoes = newSupplier("Công ty Giày Đức " + tag, "0281111111");
        long shirts = newSupplier("Xưởng Áo thun 24 " + tag, "0282222222");
        assertThat(search("q", "giay duc " + tag)).containsExactly(shoes);
        assertThat(search("q", tag.toLowerCase() + " CÔNG")).containsExactly(shoes);
        assertThat(search("q", tag)).containsExactly(shoes, shirts); // sắp theo tên
        assertThat(search("q", "giay thun " + tag)).isEmpty();
        // chữ số trong tên vẫn tìm được, và số trong từ khóa có chữ không bị hiểu là số điện thoại
        assertThat(search("q", "24")).contains(shirts);
        assertThat(search("q", "028 " + tag)).isEmpty();
    }

    @Test
    void separatorsAloneDoNotMatchEveryPhone() throws Exception {
        long id = newSupplier("NCC " + uniqueWord(), "0283333333");
        assertThat(search("q", "-")).doesNotContain(id);
        assertThat(search("q", "%")).doesNotContain(id);
    }

    @Test
    void listFiltersByStatus() throws Exception {
        String tag = uniqueWord();
        long active = newSupplier("A " + tag, "0284444444");
        long inactive = newSupplier("B " + tag, "0284444444");
        mockMvc.perform(post(PATH + "/" + inactive + "/deactivate").with(manager())).andExpect(status().isOk());
        assertThat(search("q", tag, "status", "ACTIVE")).containsExactly(active);
        assertThat(search("q", tag, "status", "INACTIVE")).containsExactly(inactive);
        mockMvc.perform(get(PATH).with(manager()).param("status", "SAI"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("status"));
    }

    /** Một nhà cung cấp có thể có nhiều chi nhánh dùng chung tên hoặc số (spec, Assumptions). */
    @Test
    void sameNameAndPhoneAreAllowed() throws Exception {
        long first = newSupplier("Trùng tên trùng số", "0285555555");
        assertThat(newSupplier("Trùng tên trùng số", "0285555555")).isNotEqualTo(first);
    }

    @Test
    void updateBumpsVersionAndOldVersionIsStale() throws Exception {
        String path = PATH + "/" + newSupplier("Tên cũ", "0286666666");
        patchJson(path, Map.of("name", "Tên mới", "phone", "028 7777 7777", "address", "12 Láng Hạ", "version", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Tên mới"))
                .andExpect(jsonPath("$.phone").value("028 7777 7777"))
                .andExpect(jsonPath("$.address").value("12 Láng Hạ"))
                .andExpect(jsonPath("$.version").value(1));
        patchJson(path, Map.of("name", "Ghi đè", "phone", "0286666666", "version", 0))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
        patchJson(path, Map.of("name", "Thiếu version", "phone", "0286666666"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("version"));
        mockMvc.perform(get(path).with(manager())).andExpect(jsonPath("$.name").value("Tên mới"));
    }

    @Test
    void deactivateAndActivateKeepTheSupplierReadable() throws Exception {
        String path = PATH + "/" + newSupplier("Ngừng rồi mở", "0288888888");
        for (int i = 0; i < 2; i++) { // lần hai giữ nguyên
            mockMvc.perform(post(path + "/deactivate").with(manager()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("INACTIVE"))
                    .andExpect(jsonPath("$.version").value(1));
        }
        mockMvc.perform(get(path).with(manager())).andExpect(jsonPath("$.status").value("INACTIVE"));
        mockMvc.perform(post(path + "/activate").with(manager()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void supplierCannotBeDeleted() throws Exception {
        String path = PATH + "/" + newSupplier("Không xóa được", "0289999999");
        mockMvc.perform(delete(path).with(manager()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists("Allow"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        mockMvc.perform(get(path).with(manager())).andExpect(status().isOk());
    }

    @Test
    void missingSupplierIsNotFoundEverywhere() throws Exception {
        String path = PATH + "/999999999";
        for (var result : List.of(
                mockMvc.perform(get(path).with(manager())),
                mockMvc.perform(post(path + "/deactivate").with(manager())),
                mockMvc.perform(post(path + "/activate").with(manager())),
                patchJson(path, Map.of("name", "X", "phone", "0912345678", "version", 0)))) {
            result.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("SUPPLIER_NOT_FOUND"));
        }
    }
}
