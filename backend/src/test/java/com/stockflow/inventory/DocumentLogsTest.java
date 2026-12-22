package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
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

/** T062: log của thao tác phiếu bị từ chối và của lỗi 500 không có token hay nội dung người dùng gửi lên. */
@ExtendWith(OutputCaptureExtension.class)
class DocumentLogsTest extends InventoryTestBase {

    private static final String NOTE = "Ghi chú riêng tư 4711";

    private String token;

    @BeforeEach
    void realLogin() throws Exception {
        String email = jdbc.queryForObject("select email from app_user where id = ?", String.class, staff);
        token = read(mockMvc.perform(request(HttpMethod.POST, "/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(email, DEFAULT_PASSWORD))).andExpect(status().isOk())).get("accessToken").asText();
    }

    private ResultActions post(String path, Object body) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private static Map<String, Object> withNote(Map<String, Object> body) {
        body.put("note", NOTE);
        return body;
    }

    private void assertNothingLeaked(CapturedOutput output) {
        assertThat(output.getAll()).doesNotContain(token).doesNotContain(NOTE);
    }

    @Test
    void aRefusedConfirmationLogsNoRequestContent(CapturedOutput output) throws Exception {
        JsonNode draft = read(post(DOCUMENTS, withNote(issue(line(createSku(), 3)))).andExpect(status().isCreated()));
        post(path(draft) + "/confirm", Map.of("version", 0)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        assertNothingLeaked(output);
    }

    /** Lỗi ràng buộc của PostgreSQL kèm nguyên cả dòng dữ liệu bị từ chối, trong đó có ghi chú. */
    @Test
    void aDatabaseFailureIsLoggedWithoutTheRowContent(CapturedOutput output) throws Exception {
        jdbc.execute("alter table stock_document add constraint test_always_fails check (note is null) not valid");
        try {
            post(DOCUMENTS, withNote(receipt())).andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        } finally {
            jdbc.execute("alter table stock_document drop constraint test_always_fails");
        }
        assertThat(output.getAll()).as("vẫn đủ để người vận hành tìm nguyên nhân")
                .contains("Unexpected error on POST " + DOCUMENTS).contains("test_always_fails");
        assertNothingLeaked(output);
    }
}
