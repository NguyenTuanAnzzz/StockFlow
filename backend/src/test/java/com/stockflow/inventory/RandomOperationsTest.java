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
 * T057 (SC-003, FR-033): 1.000 thao tác nhập, xuất, bù, hủy, xóa ngẫu nhiên từ nhiều luồng, rồi so thẻ kho với tồn kho.
 * Chạy lại với seed khác: {@code mvnw test -Dtest=RandomOperationsTest -DargLine=-DrandomOperations.seed=123}.
 * Seed cố định dãy thao tác của từng luồng; thứ tự xen kẽ giữa các luồng thì mỗi lần một khác.
 */
class RandomOperationsTest extends InventoryTestBase {

    private static final long SEED = Long.getLong("randomOperations.seed", 20260903L);
    private static final int THREADS = 5;
    private static final int ROUNDS = 5;
    private static final int OPERATIONS_PER_ROUND = 40;
    private static final int SKUS = 6;
    private static final int MAX_QUANTITY = 20;

    /** Bị từ chối vì các lý do này là đúng nghiệp vụ; lý do khác, nhất là lỗi 500, là hỏng. */
    private static final Set<String> EXPECTED_REFUSALS = Set.of("INSUFFICIENT_STOCK", "COMPENSATION_EXCEEDED",
            "DOCUMENT_NOT_DRAFT", "FORBIDDEN");

    private final List<Long> warehouses = new ArrayList<>();
    private final List<Long> skus = new ArrayList<>();
    /** Phiếu dùng chung cho mọi luồng, để nhiều luồng cùng đụng vào một phiếu. */
    private final List<JsonNode> drafts = Collections.synchronizedList(new ArrayList<>());
    private final List<JsonNode> confirmed = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, AtomicInteger> outcomes = new ConcurrentHashMap<>();

    @Test
    void ledgerMatchesStockAfterAThousandRandomOperations() throws Exception {
        warehouses.add(warehouse);
        warehouses.add(createWarehouse("INVR"));
        assignToWarehouse(warehouses.get(1), staff);
        for (int i = 0; i < SKUS; i++) {
            skus.add(createSku());
        }
        try {
            for (int round = 0; round < ROUNDS; round++) {
                runRound(round);
            }
            assertEveryKindOfOperationHappened();
            for (long each : warehouses) {
                warehouse = each;
                for (long sku : skus) {
                    assertLedgerMatchesStock(sku);
                    assertThat(quantity(sku)).isNotNegative().isEqualTo(sumOfConfirmedLines(sku));
                }
            }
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
        if (dice < 25) {
            confirmOrKeepDraft("nhập", create(randomBody(random, receipt())));
        } else if (dice < 60) {
            confirmOrKeepDraft("xuất", create(randomBody(random, issue())));
        } else if (dice < 75) {
            compensate(random);
        } else {
            JsonNode draft = pick(random, drafts);
            if (draft == null || dice < 80) {
                drafts.add(create(randomBody(random, dice % 2 == 0 ? receipt() : issue())));
            } else if (dice < 86) {
                confirmOrKeepDraft("xác nhận nháp", draft);
            } else if (dice < 93) {
                record("hủy", send(HttpMethod.POST, path(draft) + "/cancel", version(draft), asStaff()));
            } else {
                record("xóa", send(HttpMethod.DELETE, path(draft) + "?version=" + draft.get("version").asLong(), null,
                        asStaff()));
            }
        }
    }

    private void compensate(Random random) throws Exception {
        JsonNode original = pick(random, confirmed);
        if (original == null) {
            confirmOrKeepDraft("nhập", create(randomBody(random, receipt())));
            return;
        }
        JsonNode line = original.at("/lines/" + random.nextInt(original.get("lines").size()));
        Map<String, Object> body = Map.of("note", "Bù ngẫu nhiên", "lines", List.of(
                line(line.get("skuId").asLong(), 1 + random.nextInt(line.get("quantity").asInt()))));
        ResultActions created = send(HttpMethod.POST, path(original) + "/compensations", body, asStaff());
        if (record("lập bù", created)) {
            // Không đưa phiếu bù vào danh sách phiếu gốc: phiếu bù không bù tiếp được
            record("bù", confirm(read(created)));
        }
    }

    private void confirmOrKeepDraft(String name, JsonNode draft) throws Exception {
        ResultActions result = confirm(draft);
        if (record(name, result)) {
            confirmed.add(read(result));
        } else {
            drafts.add(draft);
        }
    }

    private Map<String, Object> randomBody(Random random, Map<String, Object> body) {
        List<Long> shuffled = new ArrayList<>(skus);
        Collections.shuffle(shuffled, random);
        List<Map<String, Object>> lines = new ArrayList<>();
        for (long sku : shuffled.subList(0, 1 + random.nextInt(SKUS))) {
            lines.add(line(sku, 1 + random.nextInt(MAX_QUANTITY)));
        }
        body.put("warehouseId", warehouses.get(random.nextInt(warehouses.size())));
        body.put("lines", lines);
        return body;
    }

    private static Map<String, Object> version(JsonNode document) {
        return Map.of("version", document.get("version").asLong());
    }

    private static JsonNode pick(Random random, List<JsonNode> documents) {
        synchronized (documents) {
            return documents.isEmpty() ? null : documents.get(random.nextInt(documents.size()));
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

    /** Không có thao tác nào thành công thì ba bất biến đúng một cách vô nghĩa. */
    private void assertEveryKindOfOperationHappened() {
        assertThat(outcomes).containsKeys("nhập: được", "xuất: được", "bù: được", "hủy: được", "xóa: được",
                "xuất: INSUFFICIENT_STOCK");
    }

    /** Tính lại tồn từ chính các phiếu đã xác nhận, không qua thẻ kho. */
    private long sumOfConfirmedLines(long sku) {
        return jdbc.queryForObject("""
                select coalesce(sum(case d.kind when 'RECEIPT' then l.quantity else -l.quantity end), 0)
                from stock_document_line l join stock_document d on d.id = l.document_id
                where d.status = 'CONFIRMED' and d.warehouse_id = ? and l.sku_id = ?
                """, Long.class, warehouse, sku);
    }
}
