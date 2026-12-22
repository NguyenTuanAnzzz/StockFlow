package com.stockflow.inventory;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Lớp nền cho test phiếu chuyển (tính năng 4, T013): kho đi là warehouse, người của kho đi là staff. */
abstract class TransferTestBase extends InventoryTestBase {

    static final String TRANSFERS = "/api/stock-transfers";

    long destination;
    long receiver;

    @BeforeEach
    void transferData() {
        destination = createWarehouse("INV");
        receiver = createStaff(destination);
    }

    /** Chạy trước phần dọn của lớp cha, vì phiếu chuyển trỏ tới kho. */
    @AfterEach
    void removeTransferData() {
        transactions.executeWithoutResult(tx -> {
            jdbc.execute("set local session_replication_role = replica");
            String mine = "(select id from warehouse where code like 'INV%')";
            jdbc.update("delete from stock_ledger where warehouse_id in " + mine);
            jdbc.update("delete from stock_transfer_line where transfer_id in "
                    + "(select id from stock_transfer where from_warehouse_id in " + mine + ")");
            jdbc.update("delete from stock_transfer where from_warehouse_id in " + mine);
        });
    }

    RequestPostProcessor asReceiver() {
        return asRole(receiver, "STAFF");
    }

    long createManager(long warehouseId) {
        long id = createUser(uniqueEmail("inv-manager"), DEFAULT_PASSWORD, "MANAGER");
        assignToWarehouse(warehouseId, id);
        return id;
    }

    @SafeVarargs
    final Map<String, Object> transfer(Map<String, Object>... lines) {
        return transferBetween(warehouse, destination, lines);
    }

    @SafeVarargs
    static Map<String, Object> transferBetween(long from, long to, Map<String, Object>... lines) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fromWarehouseId", from);
        body.put("toWarehouseId", to);
        body.put("lines", List.of(lines));
        return body;
    }

    ResultActions postTransfer(Map<String, Object> body) throws Exception {
        return send(HttpMethod.POST, TRANSFERS, body, asStaff());
    }

    JsonNode createTransfer(Map<String, Object> body) throws Exception {
        return read(postTransfer(body).andExpect(status().isCreated()));
    }

    static String transferPath(JsonNode transfer) {
        return TRANSFERS + "/" + transfer.get("id").asLong();
    }

    ResultActions ship(JsonNode transfer, RequestPostProcessor who) throws Exception {
        return send(HttpMethod.POST, transferPath(transfer) + "/ship",
                Map.of("version", transfer.get("version").asLong()), who);
    }

    ResultActions ship(JsonNode transfer) throws Exception {
        return ship(transfer, asStaff());
    }

    JsonNode createShipped(Map<String, Object> body) throws Exception {
        return read(ship(createTransfer(body)).andExpect(status().isOk()));
    }

    /** Một dòng của lệnh nhận hàng. */
    static Map<String, Object> received(long sku, Object quantity) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("skuId", sku);
        line.put("receivedQuantity", quantity);
        return line;
    }

    @SafeVarargs
    final ResultActions receive(JsonNode transfer, RequestPostProcessor who, Map<String, Object>... lines)
            throws Exception {
        return send(HttpMethod.POST, transferPath(transfer) + "/receive", Map.of("lines", List.of(lines)), who);
    }

    @SafeVarargs
    final ResultActions receive(JsonNode transfer, Map<String, Object>... lines) throws Exception {
        return receive(transfer, asReceiver(), lines);
    }

    /** Kho đi nhận lại hàng; reason null là body không có lý do. */
    ResultActions sendBack(JsonNode transfer, RequestPostProcessor who, String reason) throws Exception {
        return send(HttpMethod.POST, transferPath(transfer) + "/return",
                reason == null ? Map.of() : Map.of("reason", reason), who);
    }

    ResultActions sendBack(JsonNode transfer, String reason) throws Exception {
        return sendBack(transfer, asStaff(), reason);
    }

    JsonNode reloadTransfer(JsonNode transfer) throws Exception {
        return read(send(HttpMethod.GET, transferPath(transfer), null, asStaff()).andExpect(status().isOk()));
    }

    /** Nhập hàng vào kho đi. */
    void stockUp(long sku, int quantity) throws Exception {
        createConfirmed(receipt(line(sku, quantity)));
    }

    /** null nghĩa là SKU chưa từng có biến động ở kho. */
    Long quantityAt(long warehouseId, long sku) {
        List<Long> rows = jdbc.queryForList("select quantity from stock where warehouse_id = ? and sku_id = ?",
                Long.class, warehouseId, sku);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * Đưa phiếu tới một trạng thái bằng SQL, qua đúng các bước trigger cho phép, để test đọc và phân quyền không phụ thuộc
     * thao tác khác. Không đụng tồn kho và thẻ kho.
     */
    void moveTo(long transferId, String target) {
        switch (target) {
            case "DRAFT" -> { }
            case "CANCELLED" -> jdbc.update("""
                    update stock_transfer set status = 'CANCELLED', cancelled_by = ?, cancelled_at = now() where id = ?
                    """, staff, transferId);
            default -> {
                jdbc.update("""
                        update stock_transfer set status = 'IN_TRANSIT', shipped_by = ?, shipped_at = now() where id = ?
                        """, staff, transferId);
                if (target.equals("RECEIVED")) {
                    jdbc.update("update stock_transfer_line set received_quantity = quantity where transfer_id = ?",
                            transferId);
                    jdbc.update("""
                            update stock_transfer set status = 'RECEIVED', received_by = ?, received_at = now()
                            where id = ?
                            """, receiver, transferId);
                } else if (target.equals("RETURNED")) {
                    jdbc.update("""
                            update stock_transfer set status = 'RETURNED', returned_by = ?, returned_at = now(),
                                    return_reason = 'Xe hỏng' where id = ?
                            """, staff, transferId);
                }
            }
        }
    }
}
