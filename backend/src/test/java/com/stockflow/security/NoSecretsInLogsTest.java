package com.stockflow.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stockflow.support.IntegrationTestBase;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

/**
 * T065 (FR-033): chạy các luồng có bí mật với log DEBUG của Spring Web và Spring Security bật, rồi kiểm không dòng
 * log hay security_event.detail nào chứa mật khẩu, mật khẩu tạm, refresh token, access token hay mã CSRF.
 * DEBUG được bật cố ý: đó là mức log người vận hành hay bật khi điều tra sự cố.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
        "logging.level.org.springframework.web=DEBUG",
        "logging.level.org.springframework.security=DEBUG",
        "logging.level.com.stockflow=DEBUG"})
class NoSecretsInLogsTest extends IntegrationTestBase {

    private static final String TEMP_PASSWORD = "TamThoiBiMat2026";
    private static final String NEW_PASSWORD = "MoiBiMat2027";
    private static final String RESET_PASSWORD = "DatLaiBiMat2028";

    @Autowired
    ObjectMapper objectMapper;

    private final List<String> secrets = new ArrayList<>();

    /** Lấy mã CSRF thật từ server (ngẫu nhiên), để kiểm nó không lọt vào log. */
    private String realCsrfToken() throws Exception {
        String body = mockMvc.perform(get("/api/auth/csrf")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("csrfToken").asText();
    }

    private MockHttpServletResponse postAuth(String path, String csrf, String json, Cookie refresh) throws Exception {
        var req = post(path).header("X-CSRF-Token", csrf);
        Cookie csrfCookie = new Cookie("csrf_token", csrf);
        req.cookie(refresh == null ? new Cookie[] {csrfCookie} : new Cookie[] {csrfCookie, refresh});
        if (json != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mockMvc.perform(req).andReturn().getResponse();
    }

    private static String refreshCookie(MockHttpServletResponse response) {
        String setCookie = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("refresh_token=")).findFirst().orElseThrow();
        return setCookie.substring("refresh_token=".length(), setCookie.indexOf(';'));
    }

    private String remember(JsonNode tokenResponse, MockHttpServletResponse response) {
        String access = tokenResponse.get("accessToken").asText();
        secrets.add(access);
        secrets.add(refreshCookie(response));
        return access;
    }

    @Test
    void secretsNeverReachLogsOrAuditDetail(CapturedOutput output) throws Exception {
        String email = uniqueEmail("secrets");
        long id = createUser(email, DEFAULT_PASSWORD, "STAFF");
        secrets.addAll(List.of(DEFAULT_PASSWORD, TEMP_PASSWORD, NEW_PASSWORD, RESET_PASSWORD));

        String csrf = realCsrfToken();
        secrets.add(csrf);

        // đăng nhập sai rồi đúng
        postAuth("/api/auth/login", csrf, loginJson(email, "SaiMatKhau99"), null);
        secrets.add("SaiMatKhau99");
        MockHttpServletResponse login = postAuth("/api/auth/login", csrf, loginJson(email, DEFAULT_PASSWORD), null);
        assertThat(login.getStatus()).isEqualTo(200);
        String access = remember(objectMapper.readTree(login.getContentAsString()), login);

        // làm mới phiên
        MockHttpServletResponse refreshed = postAuth("/api/auth/refresh", csrf, null,
                new Cookie("refresh_token", refreshCookie(login)));
        assertThat(refreshed.getStatus()).isEqualTo(200);
        secrets.add(objectMapper.readTree(refreshed.getContentAsString()).get("accessToken").asText());

        // đổi mật khẩu
        MockHttpServletResponse changed = mockMvc.perform(post("/api/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + DEFAULT_PASSWORD + "\",\"newPassword\":\""
                                + NEW_PASSWORD + "\"}"))
                .andReturn().getResponse();
        assertThat(changed.getStatus()).isEqualTo(200);
        remember(objectMapper.readTree(changed.getContentAsString()), changed);

        // Admin tạo tài khoản với mật khẩu tạm và đặt lại mật khẩu
        mockMvc.perform(post("/api/admin/users").with(asAdmin()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + uniqueEmail("secrets-new") + "\",\"fullName\":\"Bí Mật\","
                                + "\"role\":\"STAFF\",\"temporaryPassword\":\"" + TEMP_PASSWORD + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/admin/users/{id}/reset-password", id).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"temporaryPassword\":\"" + RESET_PASSWORD + "\"}"))
                .andExpect(status().isOk());

        String logs = output.getAll();
        assertThat(logs).as("cần có log DEBUG để phép kiểm có ý nghĩa").contains("DEBUG");
        for (String secret : secrets) {
            assertThat(logs).as("log không được chứa bí mật").doesNotContain(secret);
        }

        List<String> details = jdbc.queryForList(
                "select coalesce(detail, '') from security_event where target_user_id = ? or actor_id = ?",
                String.class, id, id);
        for (String secret : secrets) {
            assertThat(details).as("security_event.detail").noneMatch(d -> d.contains(secret));
        }
    }
}
