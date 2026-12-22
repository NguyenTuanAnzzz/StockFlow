package com.stockflow.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** T003: ràng buộc và trigger của migration V3 (data-model.md tính năng 3, research R4). */
class InventorySchemaTest extends IntegrationTestBase {

    private long admin;
    private long warehouse;
    private long supplier;
    private long product;
    private long sku;

    @BeforeEach
    void data() {
        admin = adminId();
        warehouse = createWarehouse("IS");
        supplier = jdbc.queryForObject("""
                insert into supplier (name, phone, created_by, created_at, updated_by, updated_at)
                values ('NCC test', '0912345678', ?, now(), ?, now()) returning id
                """, Long.class, admin, admin);
        product = jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values ('Sản phẩm test', ?, now(), ?, now()) returning id
                """, Long.class, admin, admin);
        sku = newSku();
    }

    private static String unique(String prefix) {
        return prefix + "-" + Long.toString(System.nanoTime(), 36).toUpperCase();
    }

    private long newSku() {
        return jdbc.queryForObject("""
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Đen', 'đôi', ?, now(), ?, now()) returning id
                """, Long.class, product, unique("IS"), admin, admin);
    }

    private long insertDocument(String code, String kind, String reason, Long supplierId, String note,
            Long compensatesId) {
        return jdbc.queryForObject("""
                insert into stock_document (code, kind, reason, warehouse_id, supplier_id, document_date, note,
                        compensates_id, created_by, created_at, updated_by, updated_at)
                values (?, ?, ?, ?, ?, current_date, ?, ?, ?, now(), ?, now()) returning id
                """, Long.class, code, kind, reason, warehouse, supplierId, note, compensatesId, admin, admin);
    }

    private long document(String kind, String reason, Long supplierId, String note, Long compensatesId) {
        return insertDocument(unique("T"), kind, reason, supplierId, note, compensatesId);
    }

    private long receipt() {
        return document("RECEIPT", "SUPPLIER", supplier, null, null);
    }

    private long line(long documentId, long skuId, int quantity) {
        return jdbc.queryForObject("""
                insert into stock_document_line (document_id, sku_id, quantity, position)
                values (?, ?, ?, 0) returning id
                """, Long.class, documentId, skuId, quantity);
    }

    private void confirm(long documentId) {
        jdbc.update("update stock_document set status = 'CONFIRMED', confirmed_by = ?, confirmed_at = now() where id = ?",
                admin, documentId);
    }

    private long ledger(long lineId, int change, long balanceAfter) {
        return jdbc.queryForObject("""
                insert into stock_ledger (warehouse_id, sku_id, document_line_id, change, balance_after,
                        confirmed_by, confirmed_at)
                values (?, ?, ?, ?, ?, ?, now()) returning id
                """, Long.class, warehouse, sku, lineId, change, balanceAfter, admin);
    }

    private void stock(long quantity) {
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, ?)", warehouse, sku, quantity);
    }

    /** Kiểm cả tên ràng buộc hoặc câu của trigger, để không đạt nhầm vì một lỗi khác. */
    private static void rejected(String because, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(DataAccessException.class).hasMessageContaining(because);
    }

    @Test
    void everyReasonIsAcceptedWithItsOwnKind() {
        long original = receipt();
        assertThatCode(() -> {
            document("RECEIPT", "OPENING", null, null, null);
            document("RECEIPT", "COMPENSATION", null, "Ghi sai", original);
            document("ISSUE", "CUSTOMER", null, null, null);
            document("ISSUE", "INTERNAL", null, null, null);
            document("ISSUE", "DAMAGED", null, null, null);
            document("ISSUE", "OTHER", null, "Hàng mẫu", null);
            document("ISSUE", "COMPENSATION", null, "Ghi sai", original);
        }).doesNotThrowAnyException();
    }

    @Test
    void documentCodeIsUnique() {
        String code = unique("PN");
        insertDocument(code, "ISSUE", "CUSTOMER", null, null, null);
        rejected("stock_document_code_unique",
                () -> insertDocument(code, "ISSUE", "CUSTOMER", null, null, null));
    }

    @Test
    void reasonMustMatchKindSupplierNoteAndOriginal() {
        rejected("stock_document_reason_kind", () -> document("RECEIPT", "CUSTOMER", null, null, null));
        rejected("stock_document_reason_kind", () -> document("ISSUE", "OPENING", null, null, null));
        rejected("stock_document_supplier", () -> document("RECEIPT", "SUPPLIER", null, null, null));
        rejected("stock_document_supplier", () -> document("RECEIPT", "OPENING", supplier, null, null));
        rejected("stock_document_note_required", () -> document("ISSUE", "OTHER", null, null, null));
        rejected("stock_document_note_required", () -> document("ISSUE", "OTHER", null, "   ", null));
        rejected("stock_document_compensates", () -> document("ISSUE", "COMPENSATION", null, "Ghi sai", null));
        long original = receipt();
        rejected("stock_document_compensates", () -> document("ISSUE", "CUSTOMER", null, null, original));
    }

    @Test
    void finalStatusNeedsWhoAndWhen() {
        long id = receipt();
        rejected("stock_document_confirmed",
                () -> jdbc.update("update stock_document set status = 'CONFIRMED' where id = ?", id));
        rejected("stock_document_cancelled",
                () -> jdbc.update("update stock_document set status = 'CANCELLED' where id = ?", id));
        rejected("stock_document_confirmed", () -> jdbc.update(
                "update stock_document set confirmed_by = ?, confirmed_at = now() where id = ?", admin, id));
    }

    @Test
    void lineQuantityIsBoundedAndSkuAppearsOnce() {
        long id = receipt();
        rejected("stock_document_line_quantity", () -> line(id, sku, 0));
        rejected("stock_document_line_quantity", () -> line(id, sku, 1_000_001));
        line(id, sku, 1_000_000);
        rejected("stock_document_line_sku_unique", () -> line(id, sku, 1));
    }

    @Test
    void stockAndLedgerNeverGoNegativeAndOneLineGivesOneEntry() {
        rejected("stock_quantity", () -> stock(-1));
        stock(5);
        long id = receipt();
        long lineId = line(id, sku, 5);
        rejected("stock_ledger_balance_after", () -> ledger(lineId, -6, -1));
        rejected("stock_ledger_change", () -> ledger(lineId, 0, 5));
        ledger(lineId, 5, 5);
        rejected("stock_ledger_line_unique", () -> ledger(lineId, 5, 10));
    }

    @Test
    void ledgerIsAppendOnly() {
        stock(5);
        long entry = ledger(line(receipt(), sku, 5), 5, 5);
        rejected("append-only", () -> jdbc.update("update stock_ledger set change = 6 where id = ?", entry));
        rejected("append-only", () -> jdbc.update("delete from stock_ledger where id = ?", entry));
        rejected("append-only", () -> jdbc.execute("truncate stock_ledger"));
    }

    @Test
    void confirmedDocumentAndItsLinesAreFrozen() {
        long id = receipt();
        long lineId = line(id, sku, 5);
        confirm(id);
        assertFrozen(id, lineId);
    }

    @Test
    void cancelledDocumentAndItsLinesAreFrozen() {
        long id = receipt();
        long lineId = line(id, sku, 5);
        jdbc.update("update stock_document set status = 'CANCELLED', cancelled_by = ?, cancelled_at = now() where id = ?",
                admin, id);
        assertFrozen(id, lineId);
    }

    private void assertFrozen(long id, long lineId) {
        long otherSku = newSku();
        rejected("not a draft", () -> jdbc.update("update stock_document set note = 'x' where id = ?", id));
        rejected("not a draft", () -> jdbc.update("delete from stock_document where id = ?", id));
        rejected("not a draft", () -> line(id, otherSku, 1));
        rejected("not a draft", () -> jdbc.update("update stock_document_line set quantity = 6 where id = ?", lineId));
        rejected("not a draft", () -> jdbc.update("delete from stock_document_line where id = ?", lineId));

        long draft = receipt();
        long draftLine = line(draft, otherSku, 1);
        // không lách được bằng cách chuyển dòng của phiếu nháp sang phiếu đã khóa, hoặc ngược lại
        rejected("not a draft", () -> jdbc.update(
                "update stock_document_line set document_id = ? where id = ?", id, draftLine));
        rejected("not a draft", () -> jdbc.update(
                "update stock_document_line set document_id = ? where id = ?", draft, lineId));
    }

    @Test
    void deletingADraftRemovesItsLines() {
        long id = receipt();
        line(id, sku, 5);
        assertThat(jdbc.update("delete from stock_document where id = ?", id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from stock_document_line where document_id = ?",
                Long.class, id)).isZero();
    }

    @Test
    void documentNumberSequencesExist() {
        assertThat(jdbc.queryForObject("select nextval('receipt_number_seq')", Long.class)).isPositive();
        assertThat(jdbc.queryForObject("select nextval('issue_number_seq')", Long.class)).isPositive();
    }
}
