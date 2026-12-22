package com.stockflow.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.Caller;
import com.stockflow.support.IntegrationTestBase;
import com.stockflow.user.domain.Role;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** T006: kiểm quyền thao tác và giữ khóa chia sẻ trên kho (research R8). */
class WarehouseLockOperableTest extends IntegrationTestBase {

    private static final Set<Role> STAFF_ONLY = Set.of(Role.STAFF);

    @Autowired
    WarehouseAccessService access;

    @Autowired
    PlatformTransactionManager transactionManager;

    private TransactionTemplate tx;
    private TransactionTemplate otherTx;
    private long warehouse;
    private long staff;

    @BeforeEach
    void data() {
        tx = new TransactionTemplate(transactionManager);
        otherTx = new TransactionTemplate(transactionManager);
        otherTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        warehouse = createWarehouse("LK");
        staff = createUser(uniqueEmail("lock-staff"), DEFAULT_PASSWORD, "STAFF");
        assignToWarehouse(warehouse, staff);
    }

    private void assertForbidden(Caller caller, long warehouseId) {
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> access.lockOperable(caller, warehouseId, STAFF_ONLY)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void assignedStaffGetsTheWarehouse() {
        Long id = tx.execute(s -> access.lockOperable(new Caller(staff, Role.STAFF), warehouse, STAFF_ONLY).getId());
        assertThat(id).isEqualTo(warehouse);
    }

    @Test
    void everyoneElseIsForbidden() {
        long stranger = createUser(uniqueEmail("lock-stranger"), DEFAULT_PASSWORD, "STAFF");
        long manager = createUser(uniqueEmail("lock-manager"), DEFAULT_PASSWORD, "MANAGER");
        assignToWarehouse(warehouse, manager);

        assertForbidden(new Caller(stranger, Role.STAFF), warehouse);
        assertForbidden(new Caller(staff, Role.STAFF), 999_999_999L);
        assertForbidden(new Caller(manager, Role.MANAGER), warehouse);
        assertForbidden(new Caller(adminId(), Role.ADMIN), warehouse);
        assertForbidden(new Caller(adminId(), Role.ADMIN), 999_999_999L);
    }

    @Test
    void inactiveWarehouseIsForbidden() {
        jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", warehouse);
        assertForbidden(new Caller(staff, Role.STAFF), warehouse);
    }

    @Test
    void needsATransactionBecauseItHoldsALock() {
        assertThatThrownBy(() -> access.lockOperable(new Caller(staff, Role.STAFF), warehouse, STAFF_ONLY))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void warehouseCannotChangeWhileLockedButOthersCanShareTheLock() {
        Caller caller = new Caller(staff, Role.STAFF);
        tx.executeWithoutResult(s -> {
            access.lockOperable(caller, warehouse, STAFF_ONLY);
            // Nhân viên khác vẫn tạo phiếu cùng lúc được
            otherTx.executeWithoutResult(o -> {
                jdbc.execute("set local lock_timeout = '300ms'");
                access.lockOperable(caller, warehouse, STAFF_ONLY);
            });
            assertThatThrownBy(() -> otherTx.executeWithoutResult(o -> {
                jdbc.execute("set local lock_timeout = '300ms'");
                jdbc.update("update warehouse set status = 'INACTIVE' where id = ?", warehouse);
            })).isInstanceOf(DataAccessException.class).hasMessageContaining("lock timeout");
        });
    }
}
