package com.stockflow.warehouse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.security.Caller;
import com.stockflow.user.domain.Role;
import com.stockflow.warehouse.repository.WarehouseAssignmentRepository;
import com.stockflow.warehouse.repository.WarehouseRepository;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** T024: cửa kiểm quyền đọc theo kho (research R1, R2), không cần database. */
class WarehouseAccessServiceTest {

    private WarehouseAssignmentRepository assignments;
    private WarehouseRepository warehouses;
    private WarehouseAccessService access;

    @BeforeEach
    void setUp() {
        assignments = mock(WarehouseAssignmentRepository.class);
        warehouses = mock(WarehouseRepository.class);
        access = new WarehouseAccessService(assignments, warehouses);
    }

    @Test
    void adminReadsEveryWarehouseWithoutAnyLookup() {
        access.requireReadable(new Caller(1L, Role.ADMIN), 42L);
        verifyNoInteractions(assignments);
        assertThat(access.seesAllWarehouses(new Caller(1L, Role.ADMIN))).isTrue();
    }

    @Test
    void managerAndStaffNeedAnAssignmentRow() {
        when(assignments.existsByIdWarehouseIdAndIdUserId(42L, 7L)).thenReturn(true);
        access.requireReadable(new Caller(7L, Role.MANAGER), 42L);
        access.requireReadable(new Caller(7L, Role.STAFF), 42L);
    }

    @Test
    void withoutAssignmentTheWarehouseTableIsNeverTouched() {
        when(assignments.existsByIdWarehouseIdAndIdUserId(any(), any())).thenReturn(false);
        for (Role role : List.of(Role.MANAGER, Role.STAFF)) {
            assertThatThrownBy(() -> access.requireReadable(new Caller(7L, role), 42L))
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.getCode()).isEqualTo(ErrorCode.FORBIDDEN));
        }
        // không tra kho: kho có tồn tại hay không cũng cho cùng một câu trả lời (FR-010)
        verifyNoInteractions(warehouses);
    }

    @Test
    void accessibleIdsComeFromAssignments() {
        when(assignments.findWarehouseIdsByUserId(7L)).thenReturn(List.of(3L, 5L));
        assertThat(access.accessibleWarehouseIds(new Caller(7L, Role.STAFF))).containsExactly(3L, 5L);
        assertThat(access.seesAllWarehouses(new Caller(7L, Role.STAFF))).isFalse();
    }
}
