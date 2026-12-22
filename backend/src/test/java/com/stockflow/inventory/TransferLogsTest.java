package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** T053: log của thao tác phiếu chuyển bị từ chối và của lỗi 500 không có token, ghi chú hay lý do người dùng gửi lên. */
@ExtendWith(OutputCaptureExtension.class)
class TransferLogsTest extends TransferTestBase {

    private static final String NOTE = "Ghi chú riêng tư 4711";
    private static final String REASON = "Lý do riêng tư 4712";
    private static final String LOSS_NOTE = "Hao hụt riêng tư 4713";

    private String token;
    private long sku;

    /** staff thuộc cả hai kho, nên một token làm được mọi bước. */
    @BeforeEach
    void realLogin() throws Exception {
        assignToWarehouse(destination, staff);
        sku = createSku();
        stockUp(sku, 5);
        String email = jdbc.queryForObject("select email from app_user where id = ?", String.class, staff);
        token = read(mockMvc.perform(request(HttpMethod.POST, "/api/auth/login").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(loginJson(email, DEFAULT_PASSWORD)))
                .andExpect(status().isOk())).get("accessToken").asText();
    }

    private ResultActions post(String path, Object body) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private Map<String, Object> withNote(int quantity) {
        Map<String, Object> body = transfer(line(sku, quantity));
        body.put("note", NOTE);
        return body;
    }

    private Map<String, Object> receivedWithLoss(int quantity) {
        Map<String, Object> line = received(sku, quantity);
        line.put("lossReason", "OTHER");
        line.put("lossNote", LOSS_NOTE);
        return Map.of("lines", List.of(line));
    }

    private void assertNothingLeaked(CapturedOutput output) {
        assertThat(output.getAll()).doesNotContain(token).doesNotContain(NOTE).doesNotContain(REASON)
                .doesNotContain(LOSS_NOTE);
    }

    @Test
    void refusedStepsLogNoRequestContent(CapturedOutput output) throws Exception {
        JsonNode draft = read(post(TRANSFERS, withNote(9)).andExpect(status().isCreated()));
        post(transferPath(draft) + "/ship", Map.of("version", 0)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        post(transferPath(draft) + "/receive", receivedWithLoss(1)).andExpect(status().isConflict());
        post(transferPath(draft) + "/return", Map.of("reason", REASON)).andExpect(status().isConflict());

        JsonNode shipped = createShipped(withNote(3));
        post(transferPath(shipped) + "/receive", receivedWithLoss(4)).andExpect(status().isBadRequest());
        assertNothingLeaked(output);
    }

    /** Lỗi ràng buộc của PostgreSQL kèm nguyên cả dòng dữ liệu bị từ chối, trong đó có ghi chú và lý do. */
    @Test
    void databaseFailuresAreLoggedWithoutTheRowContent(CapturedOutput output) throws Exception {
        JsonNode shipped = createShipped(withNote(3));
        failsWhile("stock_transfer", "return_reason is null", () -> post(transferPath(shipped) + "/return",
                Map.of("reason", REASON)));
        failsWhile("stock_transfer_line", "loss_note is null", () -> post(transferPath(shipped) + "/receive",
                receivedWithLoss(1)));
        failsWhile("stock_transfer", "note is null", () -> post(TRANSFERS, withNote(1)));

        assertThat(output.getAll()).as("vẫn đủ để người vận hành tìm nguyên nhân")
                .contains("Unexpected error on POST " + TRANSFERS).contains("test_always_fails");
        assertNothingLeaked(output);
    }

    private interface Step {
        ResultActions run() throws Exception;
    }

    private void failsWhile(String table, String check, Step step) throws Exception {
        jdbc.execute("alter table " + table + " add constraint test_always_fails check (" + check + ") not valid");
        try {
            step.run().andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            jdbc.execute("alter table " + table + " drop constraint test_always_fails");
        }
    }
}
