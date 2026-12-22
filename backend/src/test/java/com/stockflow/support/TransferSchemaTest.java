package com.stockflow.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.support.TransactionTemplate;

/** T002: ràng buộc và trigger của migration V4 (data-model.md tính năng 4, research R5). */
class TransferSchemaTest extends IntegrationTestBase {

    @Autowired
    TransactionTemplate transactions;

    private long admin;
    private long from;
    private long to;
    private long product;
    private long sku;

    @BeforeEach
    void data() {
        admin = adminId();
        from = createWarehouse("TS");
        to = createWarehouse("TS");
        product = jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values ('Sản phẩm test', ?, now(), ?, now()) returning id
                """, Long.class, admin, admin);
        sku = newSku();
    }

    /** Dọn kho để không làm dài danh sách kho của test khác; tắt trigger chỉ trong transaction này của database test. */
    @AfterEach
    void removeData() {
        transactions.executeWithoutResult(tx -> {
            jdbc.execute("set local session_replication_role = replica");
            jdbc.update("delete from stock_ledger where warehouse_id in (?, ?)", from, to);
            jdbc.update("delete from stock where warehouse_id in (?, ?)", from, to);
            jdbc.update("delete from stock_transfer_line where transfer_id in "
                    + "(select id from stock_transfer where from_warehouse_id in (?, ?))", from, to);
            jdbc.update("delete from stock_transfer where from_warehouse_id in (?, ?)", from, to);
            jdbc.update("delete from stock_document_line where document_id in "
                    + "(select id from stock_document where warehouse_id = ?)", from);
            jdbc.update("delete from stock_document where warehouse_id = ?", from);
            jdbc.update("delete from warehouse where id in (?, ?)", from, to);
        });
    }

    private static String unique(String prefix) {
        return prefix + "-" + Long.toString(System.nanoTime(), 36).toUpperCase();
    }

    private long newSku() {
        return jdbc.queryForObject("""
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Đen', 'đôi', ?, now(), ?, now()) returning id
                """, Long.class, product, unique("TS"), admin, admin);
    }

    private long insertTransfer(String code, long fromId, long toId) {
        return jdbc.queryForObject("""
                insert into stock_transfer (code, from_warehouse_id, to_warehouse_id, document_date,
                        created_by, created_at, updated_by, updated_at)
                values (?, ?, ?, current_date, ?, now(), ?, now()) returning id
                """, Long.class, code, fromId, toId, admin, admin);
    }

    private long draft() {
        return insertTransfer(unique("CK"), from, to);
    }

    private long line(long transferId, long skuId, int quantity) {
        return jdbc.queryForObject("""
                insert into stock_transfer_line (transfer_id, sku_id, quantity, position)
                values (?, ?, ?, 0) returning id
                """, Long.class, transferId, skuId, quantity);
    }

    private void ship(long id) {
        jdbc.update("update stock_transfer set status = 'IN_TRANSIT', shipped_by = ?, shipped_at = now() where id = ?",
                admin, id);
    }

    private void receiveLine(long lineId, Integer received, String reason, String note) {
        jdbc.update("update stock_transfer_line set received_quantity = ?, loss_reason = ?, loss_note = ? where id = ?",
                received, reason, note, lineId);
    }

    private void receive(long id) {
        jdbc.update("update stock_transfer set status = 'RECEIVED', received_by = ?, received_at = now() where id = ?",
                admin, id);
    }

    private void sendBack(long id, String reason) {
        jdbc.update("""
                update stock_transfer set status = 'RETURNED', returned_by = ?, returned_at = now(), return_reason = ?
                where id = ?
                """, admin, reason, id);
    }

    private void cancel(long id) {
        jdbc.update("update stock_transfer set status = 'CANCELLED', cancelled_by = ?, cancelled_at = now() where id = ?",
                admin, id);
    }

    /** Phiếu có một dòng 20 cái, đưa tới trạng thái cần thử bằng các bước hợp lệ. */
    private long transferIn(String status) {
        long id = draft();
        long lineId = line(id, sku, 20);
        if (status.equals("DRAFT")) {
            return id;
        }
        if (status.equals("CANCELLED")) {
            cancel(id);
            return id;
        }
        ship(id);
        if (status.equals("RECEIVED")) {
            receiveLine(lineId, 20, null, null);
            receive(id);
        } else if (status.equals("RETURNED")) {
            sendBack(id, "Xe hỏng");
        }
        return id;
    }

    private long lineOf(long transferId) {
        return jdbc.queryForObject("select id from stock_transfer_line where transfer_id = ?", Long.class, transferId);
    }

    private void stock(long warehouse, long quantity) {
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, ?)", warehouse, sku, quantity);
    }

    private long ledger(Long documentLine, Long transferLine, String leg, int change) {
        return jdbc.queryForObject("""
                insert into stock_ledger (warehouse_id, sku_id, document_line_id, transfer_line_id, transfer_leg,
                        change, balance_after, confirmed_by, confirmed_at)
                values (?, ?, ?, ?, ?, ?, 50, ?, now()) returning id
                """, Long.class, from, sku, documentLine, transferLine, leg, change, admin);
    }

    /** Kiểm cả tên ràng buộc hoặc câu của trigger, để không đạt nhầm vì một lỗi khác. */
    private static void rejected(String because, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOf(DataAccessException.class).hasMessageContaining(because);
    }

    // ----- Phiếu

    @Test
    void codeIsUniqueAndTheTwoWarehousesDiffer() {
        String code = unique("CK");
        insertTransfer(code, from, to);
        rejected("stock_transfer_code_unique", () -> insertTransfer(code, from, to));
        rejected("stock_transfer_two_warehouses", () -> insertTransfer(unique("CK"), from, from));
    }

    @Test
    void everyStepNeedsWhoAndWhen() {
        long id = transferIn("DRAFT");
        rejected("stock_transfer_shipped",
                () -> jdbc.update("update stock_transfer set status = 'IN_TRANSIT' where id = ?", id));
        rejected("stock_transfer_cancelled",
                () -> jdbc.update("update stock_transfer set status = 'CANCELLED' where id = ?", id));
        rejected("stock_transfer_shipped",
                () -> jdbc.update("update stock_transfer set shipped_by = ?, shipped_at = now() where id = ?", admin, id));

        ship(id);
        rejected("stock_transfer_returned", () -> jdbc.update(
                "update stock_transfer set status = 'RETURNED', return_reason = 'Xe hỏng' where id = ?", id));
        rejected("stock_transfer_return_reason", () -> sendBack(id, null));
        rejected("stock_transfer_return_reason", () -> sendBack(id, "   "));
        receiveLine(lineOf(id), 20, null, null);
        rejected("stock_transfer_received",
                () -> jdbc.update("update stock_transfer set status = 'RECEIVED' where id = ?", id));
    }

    @Test
    void numberSequenceExists() {
        assertThat(jdbc.queryForObject("select nextval('transfer_number_seq')", Long.class)).isPositive();
    }

    // ----- Dòng phiếu

    @Test
    void lineQuantityIsBoundedAndSkuAppearsOnce() {
        long id = draft();
        rejected("stock_transfer_line_quantity", () -> line(id, sku, 0));
        rejected("stock_transfer_line_quantity", () -> line(id, sku, 1_000_001));
        line(id, sku, 1_000_000);
        rejected("stock_transfer_line_sku_unique", () -> line(id, sku, 1));
    }

    @Test
    void receivedQuantityAndLossMustAgree() {
        long lineId = lineOf(transferIn("IN_TRANSIT"));
        rejected("stock_transfer_line_received", () -> receiveLine(lineId, -1, "MISSING", null));
        rejected("stock_transfer_line_received", () -> receiveLine(lineId, 21, null, null));
        rejected("stock_transfer_line_loss", () -> receiveLine(lineId, 18, null, null));
        rejected("stock_transfer_line_loss", () -> receiveLine(lineId, 20, "DAMAGED", null));
        rejected("stock_transfer_line_loss", () -> receiveLine(lineId, null, "DAMAGED", null));
        rejected("stock_transfer_line_loss_reason", () -> receiveLine(lineId, 18, "STOLEN", null));
        rejected("stock_transfer_line_loss_note", () -> receiveLine(lineId, 18, "OTHER", null));
        rejected("stock_transfer_line_loss_note", () -> receiveLine(lineId, 18, "OTHER", "  "));
        rejected("stock_transfer_line_loss_note", () -> receiveLine(lineId, 20, null, "Thừa ghi chú"));
        assertThatCode(() -> {
            receiveLine(lineId, 0, "MISSING", null);
            receiveLine(lineId, 18, "DAMAGED", "Rách thùng");
            receiveLine(lineId, 18, "SHORT_SHIPPED", null);
            receiveLine(lineId, 18, "OTHER", "Khách lấy dọc đường");
            receiveLine(lineId, 20, null, null);
        }).doesNotThrowAnyException();
    }

    // ----- Thẻ kho

    @Test
    void everyLedgerEntryHasExactlyOneSource() {
        stock(from, 50);
        long transferLine = lineOf(transferIn("DRAFT"));
        long document = jdbc.queryForObject("""
                insert into stock_document (code, kind, reason, warehouse_id, document_date,
                        created_by, created_at, updated_by, updated_at)
                values (?, 'RECEIPT', 'OPENING', ?, current_date, ?, now(), ?, now()) returning id
                """, Long.class, unique("T"), from, admin, admin);
        long documentLine = jdbc.queryForObject("""
                insert into stock_document_line (document_id, sku_id, quantity, position) values (?, ?, 5, 0) returning id
                """, Long.class, document, sku);

        rejected("stock_ledger_source", () -> ledger(null, null, null, 5));
        rejected("stock_ledger_source", () -> ledger(documentLine, transferLine, "IN", 5));
        rejected("stock_ledger_transfer_leg", () -> ledger(null, transferLine, null, 5));
        rejected("stock_ledger_transfer_leg", () -> ledger(documentLine, null, "IN", 5));
        rejected("stock_ledger_transfer_leg", () -> ledger(null, transferLine, "LOSS", 5));
        assertThatCode(() -> ledger(documentLine, null, null, 5)).doesNotThrowAnyException();
    }

    @Test
    void legDecidesTheSignAndALineLeavesOnceAndArrivesOnce() {
        stock(from, 50);
        long first = lineOf(transferIn("DRAFT"));
        rejected("stock_ledger_transfer_sign", () -> ledger(null, first, "OUT", 5));
        rejected("stock_ledger_transfer_sign", () -> ledger(null, first, "IN", -5));
        rejected("stock_ledger_transfer_sign", () -> ledger(null, first, "RETURN", -5));

        ledger(null, first, "OUT", -5);
        rejected("stock_ledger_transfer_once", () -> ledger(null, first, "OUT", -5));
        ledger(null, first, "IN", 5);
        rejected("stock_ledger_transfer_once", () -> ledger(null, first, "IN", 5));
        // đã nhận thì không trả về được nữa, và ngược lại
        rejected("stock_ledger_transfer_once", () -> ledger(null, first, "RETURN", 5));
    }

    // ----- Trigger

    @ParameterizedTest
    @CsvSource({
            "DRAFT, RECEIVED", "DRAFT, RETURNED",
            "IN_TRANSIT, DRAFT", "IN_TRANSIT, IN_TRANSIT", "IN_TRANSIT, CANCELLED",
            "RECEIVED, DRAFT", "RECEIVED, IN_TRANSIT", "RECEIVED, RECEIVED", "RECEIVED, RETURNED", "RECEIVED, CANCELLED",
            "RETURNED, DRAFT", "RETURNED, IN_TRANSIT", "RETURNED, RECEIVED", "RETURNED, RETURNED", "RETURNED, CANCELLED",
            "CANCELLED, DRAFT", "CANCELLED, IN_TRANSIT", "CANCELLED, RECEIVED", "CANCELLED, RETURNED",
            "CANCELLED, CANCELLED"})
    void onlyTheFourStepsAreAllowed(String current, String next) {
        long id = transferIn(current);
        rejected("cannot go from " + current + " to " + next,
                () -> jdbc.update("update stock_transfer set status = ? where id = ?", next, id));
    }

    @Test
    void sourceWarehouseAndCodeNeverChange() {
        long id = transferIn("DRAFT");
        long other = createWarehouse("TS");
        try {
            rejected("cannot change its code or source",
                    () -> jdbc.update("update stock_transfer set from_warehouse_id = ? where id = ?", other, id));
            rejected("cannot change its code or source",
                    () -> jdbc.update("update stock_transfer set code = 'X' where id = ?", id));
            assertThat(jdbc.update("update stock_transfer set to_warehouse_id = ?, note = 'Đổi kho' where id = ?",
                    other, id)).isEqualTo(1);
        } finally {
            jdbc.update("delete from stock_transfer where id = ?", id);
            jdbc.update("delete from warehouse where id = ?", other);
        }
    }

    @Test
    void contentIsFixedOnceShipped() {
        long id = transferIn("IN_TRANSIT");
        long lineId = lineOf(id);
        receiveLine(lineId, 20, null, null);
        String receive = "update stock_transfer set status = 'RECEIVED', received_by = ?, received_at = now(), ";
        rejected("content is fixed", () -> jdbc.update(receive + "note = 'x' where id = ?", admin, id));
        rejected("content is fixed",
                () -> jdbc.update(receive + "document_date = current_date - 1 where id = ?", admin, id));
        rejected("content is fixed", () -> jdbc.update(receive + "shipped_at = now() where id = ?", admin, id));

        long otherSku = newSku();
        rejected("lines are fixed", () -> line(id, otherSku, 1));
        rejected("lines are fixed", () -> jdbc.update("delete from stock_transfer_line where id = ?", lineId));
        rejected("lines are fixed",
                () -> jdbc.update("update stock_transfer_line set quantity = 21 where id = ?", lineId));
        rejected("lines are fixed",
                () -> jdbc.update("update stock_transfer_line set sku_id = ? where id = ?", otherSku, lineId));
        rejected("is not a draft", () -> jdbc.update("delete from stock_transfer where id = ?", id));
    }

    @ParameterizedTest
    @CsvSource({"RECEIVED", "RETURNED", "CANCELLED"})
    void closedTransferAndItsLinesAreFrozen(String status) {
        long id = transferIn(status);
        long lineId = lineOf(id);
        long otherSku = newSku();
        rejected("is not a draft", () -> jdbc.update("delete from stock_transfer where id = ?", id));
        rejected("lines are fixed", () -> line(id, otherSku, 1));
        rejected("lines are fixed", () -> jdbc.update("delete from stock_transfer_line where id = ?", lineId));
        rejected("lines are fixed", () -> receiveLine(lineId, 19, "MISSING", null));

        long draftLine = line(draft(), otherSku, 1);
        rejected("lines are fixed",
                () -> jdbc.update("update stock_transfer_line set transfer_id = ? where id = ?", id, draftLine));
    }

    @Test
    void receivedNeedsEveryLineCountedAndReturnedNeedsNone() {
        long id = draft();
        long first = line(id, sku, 5);
        long second = line(id, newSku(), 5);
        ship(id);
        receiveLine(first, 5, null, null);
        rejected("lines not counted", () -> receive(id));
        rejected("lines already counted", () -> sendBack(id, "Xe hỏng"));
        receiveLine(second, 5, null, null);
        receive(id);
        assertThat(jdbc.queryForObject("select status from stock_transfer where id = ?", String.class, id))
                .isEqualTo("RECEIVED");
    }

    @Test
    void shippingRefusesLinesAlreadyCounted() {
        long id = transferIn("DRAFT");
        receiveLine(lineOf(id), 20, null, null);
        rejected("lines already counted", () -> ship(id));
    }

    @Test
    void deletingADraftRemovesItsLines() {
        long id = transferIn("DRAFT");
        assertThat(jdbc.update("delete from stock_transfer where id = ?", id)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from stock_transfer_line where transfer_id = ?",
                Long.class, id)).isZero();
    }
}
