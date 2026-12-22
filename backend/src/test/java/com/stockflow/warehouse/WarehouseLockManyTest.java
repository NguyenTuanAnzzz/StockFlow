package com.stockflow.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockflow.support.IntegrationTestBase;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** T004: giữ khóa chia sẻ trên cả hai kho của một phiếu chuyển (tính năng 4, research R3), và danh sách kho đến. */
class WarehouseLockManyTest extends IntegrationTestBase {

    @Autowired
    WarehouseAccessService access;

    @Autowired
    PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private TransactionTemplate otherTx;
    private long first;
    private long second;

    @BeforeEach
    void data() {
        tx = new TransactionTemplate(transactionManager);
        otherTx = new TransactionTemplate(transactionManager);
        otherTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        first = createWarehouse("LM");
        second = createWarehouse("LM");
    }

    @AfterEach
    void removeWarehouses() {
        jdbc.update("delete from warehouse where id in (?, ?)", first, second);
    }

    @Test
    void returnsExistingWarehousesInIdOrder() {
        List<Long> ids = tx.execute(s -> access.lockForShare(List.of(second, 999_999_999L, first)).stream()
                .map(Warehouse::getId).toList());
        assertThat(ids).containsExactly(first, second);
    }

    @Test
    void neitherWarehouseCanBeClosedWhileLocked() {
        tx.executeWithoutResult(s -> {
            access.lockForShare(List.of(first, second));
            // phiếu chuyển khác giữa cùng hai kho vẫn chạy được
            otherTx.executeWithoutResult(o -> {
                jdbc.execute("set local lock_timeout = '300ms'");
                access.lockForShare(List.of(second, first));
            });
            for (long id : new long[] {first, second}) {
                assertThatThrownBy(() -> otherTx.executeWithoutResult(o -> {
                    jdbc.execute("set local lock_timeout = '300ms'");
                    jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", id);
                })).isInstanceOf(DataAccessException.class).hasMessageContaining("lock timeout");
            }
        });
    }

    @Test
    void needsATransactionBecauseItHoldsALock() {
        assertThatThrownBy(() -> access.lockForShare(List.of(first)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void activeWarehousesAreSortedByCodeWithoutClosedOnes() {
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", second);
        List<Warehouse> active = access.activeWarehouses();
        assertThat(active).extracting(Warehouse::getId).contains(first).doesNotContain(second);
        assertThat(active).extracting(Warehouse::getCode).isSorted();
    }
}
