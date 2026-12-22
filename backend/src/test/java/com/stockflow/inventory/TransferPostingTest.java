package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockflow.inventory.domain.TransferLeg;
import com.stockflow.inventory.service.StockPostingService;
import com.stockflow.inventory.service.StockPostingService.Movement;
import com.stockflow.inventory.service.StockPostingService.PostingResult;
import com.stockflow.inventory.service.StockPostingService.Shortage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;

/** T003: ghi tồn kho và thẻ kho từ phiếu chuyển, qua cùng một cửa với phiếu nhập, xuất (tính năng 4, research R4). */
class TransferPostingTest extends InventoryTestBase {

    @Autowired
    StockPostingService posting;

    private long destination;
    private long admin;

    @BeforeEach
    void twoWarehouses() {
        destination = createWarehouse("INV");
        admin = adminId();
    }

    /** Chạy trước phần dọn của lớp nền: thẻ kho trỏ tới dòng phiếu chuyển, phiếu chuyển trỏ tới kho. */
    @AfterEach
    void removeTransfers() {
        transactions.executeWithoutResult(tx -> {
            jdbc.execute("set local session_replication_role = replica");
            jdbc.update("delete from stock_ledger where warehouse_id in (?, ?)", warehouse, destination);
            jdbc.update("delete from stock_transfer_line where transfer_id in "
                    + "(select id from stock_transfer where from_warehouse_id = ?)", warehouse);
            jdbc.update("delete from stock_transfer where from_warehouse_id = ?", warehouse);
        });
    }

    private long transferLine(long sku, int quantity) {
        long transfer = jdbc.queryForObject("""
                insert into stock_transfer (code, from_warehouse_id, to_warehouse_id, document_date,
                        created_by, created_at, updated_by, updated_at)
                values (?, ?, ?, current_date, ?, now(), ?, now()) returning id
                """, Long.class, uniqueCode("CK"), warehouse, destination, admin, admin);
        return jdbc.queryForObject("""
                insert into stock_transfer_line (transfer_id, sku_id, quantity, position)
                values (?, ?, ?, 0) returning id
                """, Long.class, transfer, sku, quantity);
    }

    private void stock(long sku, long quantity) {
        jdbc.update("insert into stock (warehouse_id, sku_id, quantity) values (?, ?, ?)", warehouse, sku, quantity);
    }

    private PostingResult post(long warehouseId, TransferLeg leg, Movement... movements) {
        List<Movement> all = List.of(movements);
        return transactions.execute(tx -> posting.post(
                posting.lock(warehouseId, all.stream().map(Movement::skuId).toList(), leg == TransferLeg.IN),
                all, admin, leg));
    }

    private List<Map<String, Object>> ledger(long warehouseId, long sku) {
        return jdbc.queryForList("""
                select document_line_id, transfer_line_id, transfer_leg, change, balance_after, confirmed_by
                from stock_ledger where warehouse_id = ? and sku_id = ? order by id
                """, warehouseId, sku);
    }

    private long quantity(long warehouseId, long sku) {
        return jdbc.queryForObject("select quantity from stock where warehouse_id = ? and sku_id = ?", Long.class,
                warehouseId, sku);
    }

    @Test
    void goingOutThenArrivingWritesBothWarehouses() {
        long sku = createSku();
        stock(sku, 10);
        long line = transferLine(sku, 4);

        PostingResult out = post(warehouse, TransferLeg.OUT, new Movement(line, sku, -4));
        PostingResult in = post(destination, TransferLeg.IN, new Movement(line, sku, 3));

        assertThat(out.posted()).isTrue();
        assertThat(in.confirmedAt()).isAfterOrEqualTo(out.confirmedAt());
        assertThat(quantity(warehouse, sku)).isEqualTo(6);
        assertThat(quantity(destination, sku)).isEqualTo(3);
        assertThat(ledger(warehouse, sku)).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("document_line_id", null).containsEntry("transfer_line_id", line)
                .containsEntry("transfer_leg", "OUT").containsEntry("change", -4)
                .containsEntry("balance_after", 6L).containsEntry("confirmed_by", admin));
        assertThat(ledger(destination, sku)).singleElement().satisfies(row -> assertThat(row)
                .containsEntry("transfer_line_id", line).containsEntry("transfer_leg", "IN")
                .containsEntry("change", 3).containsEntry("balance_after", 3L));
    }

    @Test
    void returningPutsStockBackAtTheSource() {
        long sku = createSku();
        stock(sku, 10);
        long line = transferLine(sku, 4);
        post(warehouse, TransferLeg.OUT, new Movement(line, sku, -4));
        post(warehouse, TransferLeg.RETURN, new Movement(line, sku, 4));

        assertThat(quantity(warehouse, sku)).isEqualTo(10);
        assertThat(ledger(warehouse, sku)).extracting(row -> row.get("transfer_leg")).containsExactly("OUT", "RETURN");
        assertThat(ledger(warehouse, sku)).extracting(row -> row.get("balance_after")).containsExactly(6L, 10L);
    }

    @Test
    void shortageWritesNothing() {
        long enough = createSku();
        long little = createSku();
        stock(enough, 10);
        stock(little, 1);

        PostingResult result = post(warehouse, TransferLeg.OUT,
                new Movement(transferLine(enough, 2), enough, -2), new Movement(transferLine(little, 3), little, -3));

        assertThat(result.posted()).isFalse();
        assertThat(result.shortages()).containsExactly(new Shortage(little, 3, 1));
        assertThat(quantity(warehouse, enough)).isEqualTo(10);
        assertThat(ledger(warehouse, enough)).isEmpty();
    }

    /** Kho đến nhận 0 ở mọi dòng: không có biến động nào nhưng vẫn cần thời điểm để ghi lên phiếu (FR-024). */
    @Test
    void nothingToPostStillGivesATime() {
        PostingResult result = post(destination, TransferLeg.IN);
        assertThat(result.posted()).isTrue();
        assertThat(result.confirmedAt()).isNotNull();
        assertThat(jdbc.queryForObject("select count(*) from stock where warehouse_id = ?", Long.class, destination))
                .isZero();
    }

    @Test
    void refusesToRunOutsideATransaction() {
        assertThatThrownBy(() -> posting.post(null, List.of(), admin, TransferLeg.OUT))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
