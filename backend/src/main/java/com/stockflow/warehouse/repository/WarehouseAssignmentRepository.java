package com.stockflow.warehouse.repository;

import com.stockflow.warehouse.domain.WarehouseAssignment;
import com.stockflow.warehouse.domain.WarehouseAssignmentId;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WarehouseAssignmentRepository extends JpaRepository<WarehouseAssignment, WarehouseAssignmentId> {

    /** Kiểm quyền đọc kho: một truy vấn theo khóa chính ghép, chạy ở mọi request (research R1). */
    boolean existsByIdWarehouseIdAndIdUserId(Long warehouseId, Long userId);

    @Query("select a.id.warehouseId from WarehouseAssignment a where a.id.userId = :userId")
    List<Long> findWarehouseIdsByUserId(@Param("userId") Long userId);

    /** Một người được phân trong kho, kèm thông tin tài khoản. */
    interface MemberRow {
        Long getUserId();

        String getFullName();

        String getRole();

        String getEmail();

        String getStatus();

        Instant getAssignedAt();
    }

    @Query(value = """
            select u.id as userId, u.full_name as fullName, u.role as role, u.email as email,
                   u.status as status, a.assigned_at as assignedAt
            from warehouse_assignment a join app_user u on u.id = a.user_id
            where a.warehouse_id = :warehouseId
            order by u.full_name, u.id
            """, nativeQuery = true)
    List<MemberRow> findMembers(@Param("warehouseId") Long warehouseId);
}
