package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/** T036: tạo và sửa phiếu xuất nháp (US2). */
class IssueApiTest extends InventoryTestBase {

    private void rejected(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[*].field", hasItem(field)));
    }

    private ResultActions postIssue(Map<String, Object> body) throws Exception {
        return send(HttpMethod.POST, DOCUMENTS, body, asStaff());
    }

    @Test
    void createsADraftWithItsOwnNumberSeriesAndWithoutTouchingStock() throws Exception {
        long sku = createSku();
        createConfirmed(receipt(line(sku, 10)));

        JsonNode document = create(issue(line(sku, 4)));

        assertThat(document.get("code").asText()).matches("PX-\\d{6,}");
        assertThat(document.get("kind").asText()).isEqualTo("ISSUE");
        assertThat(document.get("reason").asText()).isEqualTo("CUSTOMER");
        assertThat(document.get("status").asText()).isEqualTo("DRAFT");
        assertThat(document.get("supplier").isNull()).isTrue();
        assertThat(quantity(sku)).isEqualTo(10);
        assertThat(ledgerCount(sku)).isEqualTo(1);
        assertThat(reload(document)).isEqualTo(document);

        String next = create(issue()).get("code").asText();
        assertThat(Long.parseLong(next.substring(3)))
                .isGreaterThan(Long.parseLong(document.get("code").asText().substring(3)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CUSTOMER", "INTERNAL", "DAMAGED"})
    void theseReasonsNeedNoNote(String reason) throws Exception {
        Map<String, Object> body = issue();
        body.put("reason", reason);
        JsonNode document = create(body);
        assertThat(document.get("reason").asText()).isEqualTo(reason);
        assertThat(document.get("note").isNull()).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void otherReasonNeedsANote(String note) throws Exception {
        Map<String, Object> body = issue();
        body.put("reason", "OTHER");
        body.put("note", note);
        rejected(postIssue(body), "note");

        body.put("note", "Hàng mẫu cho triển lãm");
        JsonNode document = create(body);
        assertThat(document.get("note").asText()).isEqualTo("Hàng mẫu cho triển lãm");

        // sửa cũng theo cùng quy tắc
        Map<String, Object> edited = patch(document);
        edited.put("note", note);
        rejected(update(document, edited), "note");
        edited.put("reason", "DAMAGED");
        update(document, edited).andExpect(status().isOk());
    }

    @Test
    void anIssueHasNoSupplier() throws Exception {
        Map<String, Object> body = issue();
        body.put("supplierId", supplier);
        rejected(postIssue(body), "supplierId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUPPLIER", "OPENING", "COMPENSATION", "GIFT"})
    void reasonMustBeAnIssueReasonStaffMayChoose(String reason) throws Exception {
        Map<String, Object> body = issue();
        body.put("reason", reason);
        body.put("note", "Ghi chú");
        rejected(postIssue(body), "reason");
    }

    @Test
    void aDraftMayAskForMoreThanIsInStockAndShowsWhatIsLeft() throws Exception {
        long some = createSku();
        long never = createSku();
        createConfirmed(receipt(line(some, 6)));
        // tồn ở kho khác không được tính vào kho của phiếu
        long elsewhere = createWarehouse("INV4");
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, 99)", elsewhere, never);

        JsonNode document = create(issue(line(some, 7), line(never, 2)));

        assertThat(document.at("/lines/0/quantity").asInt()).isEqualTo(7);
        assertThat(document.at("/lines/0/stockQuantity").asInt()).isEqualTo(6);
        assertThat(document.at("/lines/1/stockQuantity").asInt()).isZero();

        // nháp không giữ chỗ hàng (FR-019)
        assertThat(quantity(some)).isEqualTo(6);
        JsonNode saved = read(update(document, patch(document, line(some, 1000))).andExpect(status().isOk()));
        assertThat(saved.at("/lines/0/quantity").asInt()).isEqualTo(1000);
    }

    @Test
    void issuesAndReceiptsAreListedApart() throws Exception {
        create(receipt());
        JsonNode document = create(issue(line(createSku(), 1)));

        JsonNode page = read(send(HttpMethod.GET, DOCUMENTS + "?kind=ISSUE", null, asStaff()).andExpect(status().isOk()));
        assertThat(page.get("totalElements").asInt()).isEqualTo(1);
        assertThat(page.at("/content/0/id")).isEqualTo(document.get("id"));
        assertThat(page.at("/content/0/code")).isEqualTo(document.get("code"));
    }
}
