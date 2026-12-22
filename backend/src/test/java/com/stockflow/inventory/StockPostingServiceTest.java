package com.stockflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockflow.inventory.service.StockPostingService;
import com.stockflow.inventory.service.StockPostingService.LockedStock;
import com.stockflow.inventory.service.StockPostingService.Movement;
import com.stockflow.inventory.service.StockPostingService.PostingResult;
import com.stockflow.inventory.service.StockPostingService.Shortage;
import com.stockflow.support.IntegrationTestBase;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** T005: cửa duy nhất ghi tồn kho và thẻ kho (research R2, R3), trên PostgreSQL thật. */
class StockPostingServiceTest extends IntegrationTestBase {

    @Autowired
    StockPostingService posting;

    @Autowired
    PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private long admin;
    private long warehouse;
    private long product;

    @BeforeEach
    void data() {
        tx = new TransactionTemplate(transactionManager);
        admin = adminId();
        warehouse = createWarehouse("SP");
        product = jdbc.queryForObject("""
                insert into product (name, created_by, created_at, updated_by, updated_at)
                values ('Sản phẩm test', ?, now(), ?, now()) returning id
                """, Long.class, admin, admin);
    }

    private static String unique(String prefix) {
        return prefix + "-" + Long.toString(System.nanoTime(), 36).toUpperCase();
    }

    private long newSku() {
        return jdbc.queryForObject("""
                insert into sku (product_id, code, variant, unit, created_by, created_at, updated_by, updated_at)
                values (?, ?, 'Đen', 'đôi', ?, now(), ?, now()) returning id
                """, Long.class, product, unique("SP"), admin, admin);
    }

    /** Mỗi biến động cần một dòng phiếu thật để thẻ kho trỏ tới. */
    private Movement movement(long sku, int change) {
        String kind = change > 0 ? "RECEIPT" : "ISSUE";
        String reason = change > 0 ? "OPENING" : "CUSTOMER";
        long document = jdbc.queryForObject("""
                insert into stock_document (code, kind, reason, warehouse_id, document_date,
                        created_by, created_at, updated_by, updated_at)
                values (?, ?, ?, ?, current_date, ?, now(), ?, now()) returning id
                """, Long.class, unique("T"), kind, reason, warehouse, admin, admin);
        long line = jdbc.queryForObject("""
                insert into stock_document_line (document_id, sku_id, quantity, position)
                values (?, ?, ?, 0) returning id
                """, Long.class, document, sku, Math.abs(change));
        return new Movement(line, sku, change);
    }

    private PostingResult post(List<Movement> movements) {
        return tx.execute(status -> {
            boolean receiving = movements.stream().anyMatch(m -> m.change() > 0);
            LockedStock locked = posting.lock(warehouse, movements.stream().map(Movement::skuId).toList(), receiving);
            return posting.post(locked, movements, admin);
        });
    }

    private Long quantity(long sku) {
        List<Long> rows = jdbc.queryForList("select quantity from stock where warehouse_id = ? and sku_id = ?",
                Long.class, warehouse, sku);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<Map<String, Object>> ledger(long sku) {
        return jdbc.queryForList("""
                select change, balance_after, confirmed_by, confirmed_at from stock_ledger
                where warehouse_id = ? and sku_id = ? order by id
                """, warehouse, sku);
    }

    /** FR-033: mỗi dòng nối tiếp dòng trước, dòng cuối bằng tồn hiện tại, thời điểm không đi lùi. */
    private void assertLedgerMatchesStock(long sku) {
        long balance = 0;
        Instant previous = Instant.EPOCH;
        for (Map<String, Object> row : ledger(sku)) {
            balance += ((Number) row.get("change")).longValue();
            assertThat(((Number) row.get("balance_after")).longValue()).isEqualTo(balance);
            Instant at = ((java.sql.Timestamp) row.get("confirmed_at")).toInstant();
            assertThat(at).isAfterOrEqualTo(previous);
            previous = at;
        }
        assertThat(quantity(sku)).isEqualTo(balance);
    }

    @Test
    void postingCreatesStockAndOneLedgerEntryPerMovement() {
        long sku = newSku();
        assertThat(quantity(sku)).isNull();

        PostingResult first = post(List.of(movement(sku, 20)));
        assertThat(first.posted()).isTrue();
        assertThat(first.confirmedAt()).isNotNull();
        post(List.of(movement(sku, -4)));
        post(List.of(movement(sku, -6)));

        assertThat(quantity(sku)).isEqualTo(10);
        assertThat(ledger(sku)).extracting(r -> ((Number) r.get("balance_after")).intValue())
                .containsExactly(20, 16, 10);
        assertThat(ledger(sku)).allSatisfy(r -> assertThat(((Number) r.get("confirmed_by")).longValue()).isEqualTo(admin));
        assertLedgerMatchesStock(sku);
    }

    @Test
    void everyShortageIsReportedAndNothingIsWritten() {
        long enough = newSku();
        long little = newSku();
        long never = newSku();
        post(List.of(movement(enough, 10), movement(little, 6)));

        PostingResult result = post(List.of(movement(never, -2), movement(enough, -1), movement(little, -7)));

        assertThat(result.posted()).isFalse();
        assertThat(result.shortages()).containsExactlyInAnyOrder(
                new Shortage(little, 7, 6), new Shortage(never, 2, 0));
        assertThat(quantity(enough)).isEqualTo(10);
        assertThat(quantity(little)).isEqualTo(6);
        assertThat(quantity(never)).isNull();
        assertThat(ledger(enough)).hasSize(1);
    }

    @Test
    void takingExactlyWhatIsLeftIsAllowed() {
        long sku = newSku();
        post(List.of(movement(sku, 3)));
        assertThat(post(List.of(movement(sku, -3))).posted()).isTrue();
        assertThat(quantity(sku)).isZero();
    }

    @Test
    void refusesToRunOutsideATransaction() {
        long sku = newSku();
        assertThatThrownBy(() -> posting.lock(warehouse, List.of(sku), true))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void lockReadsFreshQuantityEvenIfReadEarlierInTheSameTransaction() {
        long sku = newSku();
        post(List.of(movement(sku, 5)));
        Movement elsewhere = movement(sku, 3);
        TransactionTemplate other = new TransactionTemplate(transactionManager);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        tx.executeWithoutResult(status -> {
            assertThat(quantity(sku)).isEqualTo(5);
            other.executeWithoutResult(s -> posting.post(posting.lock(warehouse, List.of(sku), true),
                    List.of(elsewhere), admin));
            assertThat(posting.lock(warehouse, List.of(sku), false).quantityOf(sku)).isEqualTo(8);
        });
    }

    @Test
    void oppositeOrderNeverDeadlocks() throws Exception {
        long a = newSku();
        long b = newSku();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 50; i++) {
                List<Movement> forward = List.of(movement(a, 1), movement(b, 1));
                List<Movement> backward = List.of(movement(b, 1), movement(a, 1));
                CyclicBarrier start = new CyclicBarrier(2);
                List<Future<PostingResult>> results = new ArrayList<>();
                for (List<Movement> movements : List.of(forward, backward)) {
                    Callable<PostingResult> task = () -> {
                        start.await(10, TimeUnit.SECONDS);
                        return post(movements);
                    };
                    results.add(pool.submit(task));
                }
                for (Future<PostingResult> result : results) {
                    assertThat(result.get(20, TimeUnit.SECONDS).posted()).isTrue();
                }
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(quantity(a)).isEqualTo(100);
        assertThat(quantity(b)).isEqualTo(100);
        assertLedgerMatchesStock(a);
        assertLedgerMatchesStock(b);
    }

    @Test
    void waitingForALockGivesUpAfterFiveSeconds() {
        long sku = newSku();
        post(List.of(movement(sku, 5)));
        TransactionTemplate other = new TransactionTemplate(transactionManager);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        tx.executeWithoutResult(status -> {
            posting.lock(warehouse, List.of(sku), false);
            Instant started = Instant.now();
            assertThatThrownBy(() -> other.executeWithoutResult(s -> posting.lock(warehouse, List.of(sku), false)))
                    .isInstanceOf(PessimisticLockingFailureException.class);
            assertThat(Duration.between(started, Instant.now())).isBetween(Duration.ofSeconds(4), Duration.ofSeconds(9));
        });
    }
}
