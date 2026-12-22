package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.ResultActions;

/**
 * T051 (SC-003, FR-023): 1.000 thao tác nhập, xuất, chuyển, nhận đủ, nhận thiếu, nhận lại giữa 3 kho từ nhiều luồng, rồi
 * kiểm không món hàng nào sinh ra hay mất đi mà không có phiếu.
 * Chạy lại với seed khác: {@code mvnw test -Dtest=RandomTransfersTest -DargLine=-DrandomTransfers.seed=123}.
 * Seed cố định dãy lựa chọn của từng luồng; thứ tự xen kẽ giữa các luồng thì mỗi lần một khác.
 */
class RandomTransfersTest extends TransferTestBase {

    private static final long SEED = Long.getLong("randomTransfers.seed", 20261222L);
    private static final int THREADS = 5;
    private static final int ROUNDS = 5;
    private static final int OPERATIONS_PER_ROUND = 40;
    private static final int SKUS = 5;
    private static final int MAX_QUANTITY = 20;

    /** Bị từ chối vì các lý do này là đúng nghiệp vụ; lý do khác, nhất là lỗi 500, là hỏng. */
    private static final Set<String> EXPECTED_REFUSALS = Set.of("INSUFFICIENT_STOCK", "TRANSFER_NOT_IN_TRANSIT");

    private final List<Long> warehouses = new ArrayList<>();
    private final List<Long> skus = new ArrayList<>();
    /** Dùng chung cho mọi luồng, để có lúc hai luồng cùng nhận, hoặc một nhận một nhận lại, đúng một phiếu. */
    private final List<JsonNode> onTheWay = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, AtomicInteger> outcomes = new ConcurrentHashMap<>();

    @Test
    void nothingAppearsOrVanishesAfterAThousandRandomOperations() throws Exception {
        warehouses.addAll(List.of(warehouse, destination, createWarehouse("INVR")));
        assignToWarehouse(destination, staff);
        assignToWarehouse(warehouses.get(2), staff);
        for (int i = 0; i < SKUS; i++) {
            skus.add(createSku());
        }
        try {
            for (int round = 0; round < ROUNDS; round++) {
                runRound(round);
            }
            assertEveryKindOfOperationHappened();
            for (long sku : skus) {
                assertNothingLost(sku);
                for (long each : warehouses) {
                    warehouse = each;
                    assertLedgerMatchesStock(sku);
                    assertThat(quantity(sku)).isNotNegative().isEqualTo(stockAccordingToDocuments(sku));
                }
            }
            assertEveryReceivedLineExplainsItsLoss();
        } catch (Throwable failure) {
            throw new AssertionError("Hỏng với seed " + SEED + ", kết quả thao tác " + outcomes, failure);
        }
    }

    private void runRound(int round) throws Exception {
        List<Callable<Void>> threads = new ArrayList<>();
        for (int thread = 0; thread < THREADS; thread++) {
            Random random = new Random(SEED + 1000L * round + thread);
            threads.add(() -> {
                for (int i = 0; i < OPERATIONS_PER_ROUND; i++) {
                    operate(random);
                }
                return null;
            });
        }
        @SuppressWarnings("unchecked")
        Callable<Void>[] tasks = threads.toArray(new Callable[0]);
        together(tasks);
    }

    private void operate(Random random) throws Exception {
        int dice = random.nextInt(100);
        JsonNode transfer = dice < 62 ? null : pick(random);
        if (dice < 22) {
            record("nhập", confirm(create(randomDocument(random, receipt()))));
        } else if (dice < 37) {
            record("xuất", confirm(create(randomDocument(random, issue()))));
        } else if (transfer == null) {
            ship(random);
        } else if (dice < 77) {
            finish("nhận đủ", transfer, receive(transfer, asStaff(), receivedLines(transfer, random, false)));
        } else if (dice < 90) {
            finish("nhận thiếu", transfer, receive(transfer, asStaff(), receivedLines(transfer, random, true)));
        } else {
            finish("nhận lại", transfer, sendBack(transfer, "Trả ngẫu nhiên"));
        }
    }

    private void ship(Random random) throws Exception {
        int from = random.nextInt(warehouses.size());
        int to = (from + 1 + random.nextInt(warehouses.size() - 1)) % warehouses.size();
        Map<String, Object> body = transferBetween(warehouses.get(from), warehouses.get(to));
        body.put("lines", randomLines(random));
        ResultActions shipped = ship(createTransfer(body));
        if (record("chuyển", shipped)) {
            onTheWay.add(read(shipped));
        }
    }

    /** Bị từ chối nghĩa là luồng khác đã kết thúc phiếu này trước. */
    private void finish(String name, JsonNode transfer, ResultActions result) throws Exception {
        if (record(name, result)) {
            onTheWay.remove(transfer);
        }
    }

    /** Nhận thiếu thì dòng đầu luôn thiếu, các dòng sau tùy ngẫu nhiên. */
    @SuppressWarnings("unchecked")
    private static Map<String, Object>[] receivedLines(JsonNode transfer, Random random, boolean shortage) {
        List<Map<String, Object>> lines = new ArrayList<>();
        for (JsonNode line : transfer.get("lines")) {
            int sent = line.get("quantity").asInt();
            boolean missing = shortage && (lines.isEmpty() || random.nextBoolean());
            Map<String, Object> body = received(line.get("skuId").asLong(), missing ? random.nextInt(sent) : sent);
            if (missing) {
                body.put("lossReason", "MISSING");
            }
            lines.add(body);
        }
        return lines.toArray(new Map[0]);
    }

    private Map<String, Object> randomDocument(Random random, Map<String, Object> body) {
        body.put("warehouseId", warehouses.get(random.nextInt(warehouses.size())));
        body.put("lines", randomLines(random));
        return body;
    }

    private List<Map<String, Object>> randomLines(Random random) {
        List<Long> shuffled = new ArrayList<>(skus);
        Collections.shuffle(shuffled, random);
        List<Map<String, Object>> lines = new ArrayList<>();
        for (long sku : shuffled.subList(0, 1 + random.nextInt(3))) {
            lines.add(line(sku, 1 + random.nextInt(MAX_QUANTITY)));
        }
        return lines;
    }

    private JsonNode pick(Random random) {
        synchronized (onTheWay) {
            return onTheWay.isEmpty() ? null : onTheWay.get(random.nextInt(onTheWay.size()));
        }
    }

    /** Trả về thao tác có thành công không. */
    private boolean record(String name, ResultActions result) throws Exception {
        boolean success = statusOf(result) < 300;
        String outcome = success ? "được" : read(result).path("code").asText();
        if (!success) {
            assertThat(EXPECTED_REFUSALS).as(name + " trả " + statusOf(result)).contains(outcome);
        }
        outcomes.computeIfAbsent(name + ": " + outcome, key -> new AtomicInteger()).incrementAndGet();
        return success;
    }

    /** Không có thao tác nào thành công thì các bất biến đúng một cách vô nghĩa. */
    private void assertEveryKindOfOperationHappened() {
        assertThat(outcomes).containsKeys("nhập: được", "xuất: được", "chuyển: được", "nhận đủ: được",
                "nhận thiếu: được", "nhận lại: được", "chuyển: INSUFFICIENT_STOCK");
    }

    /** Tồn mọi kho + hàng trên đường + hao hụt = tổng nhập - tổng xuất. */
    private void assertNothingLost(long sku) {
        long inStock = sum("select sum(quantity) from stock where sku_id = ?", sku);
        long inTransit = sum("""
                select sum(l.quantity) from stock_transfer_line l join stock_transfer t on t.id = l.transfer_id
                where t.status = 'IN_TRANSIT' and l.sku_id = ?
                """, sku);
        long lost = sum("""
                select sum(l.quantity - l.received_quantity)
                from stock_transfer_line l join stock_transfer t on t.id = l.transfer_id
                where t.status = 'RECEIVED' and l.sku_id = ?
                """, sku);
        long broughtIn = sum("""
                select sum(case d.kind when 'RECEIPT' then l.quantity else -l.quantity end)
                from stock_document_line l join stock_document d on d.id = l.document_id
                where d.status = 'CONFIRMED' and l.sku_id = ?
                """, sku);
        assertThat(inStock + inTransit + lost).as("tồn %d, trên đường %d, hao hụt %d", inStock, inTransit, lost)
                .isEqualTo(broughtIn);
    }

    /** Tính lại tồn của kho đang xét từ chính các phiếu, không qua thẻ kho. */
    private long stockAccordingToDocuments(long sku) {
        return sum("""
                select sum(case d.kind when 'RECEIPT' then l.quantity else -l.quantity end)
                from stock_document_line l join stock_document d on d.id = l.document_id
                where d.status = 'CONFIRMED' and d.warehouse_id = ? and l.sku_id = ?
                """, warehouse, sku)
                - sum("""
                select sum(l.quantity) from stock_transfer_line l join stock_transfer t on t.id = l.transfer_id
                where t.status in ('IN_TRANSIT', 'RECEIVED') and t.from_warehouse_id = ? and l.sku_id = ?
                """, warehouse, sku)
                + sum("""
                select sum(l.received_quantity) from stock_transfer_line l join stock_transfer t on t.id = l.transfer_id
                where t.status = 'RECEIVED' and t.to_warehouse_id = ? and l.sku_id = ?
                """, warehouse, sku);
    }

    private void assertEveryReceivedLineExplainsItsLoss() {
        Object[] mine = warehouses.toArray();
        assertThat(sum("""
                select count(*) from stock_transfer_line l join stock_transfer t on t.id = l.transfer_id
                where t.from_warehouse_id in (?, ?, ?) and t.status = 'RECEIVED'
                  and (l.received_quantity is null or l.received_quantity not between 0 and l.quantity
                       or (l.received_quantity < l.quantity) <> (l.loss_reason is not null))
                """, mine)).isZero();
    }

    private long sum(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }
}
