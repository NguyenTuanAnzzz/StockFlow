package com.stockflow.warehouse.repository;

import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.domain.WarehouseStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long>, JpaSpecificationExecutor<Warehouse> {

    /** @param normalizedCode mã đã trim và viết hoa */
    boolean existsByCode(String normalizedCode);

    /** Nhiều người giữ được cùng lúc, nhưng kho không đổi trạng thái được cho tới khi họ xong (tính năng 3, R8). */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select w from Warehouse w where w.id = :id")
    Optional<Warehouse> lockForShare(@Param("id") Long id);

    /** Như {@link #lockForShare} cho nhiều kho, khóa theo id tăng dần để mọi nơi gọi cùng một thứ tự (tính năng 4, R3). */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select w from Warehouse w where w.id in :ids order by w.id")
    List<Warehouse> lockAllForShare(@Param("ids") Collection<Long> ids);

    List<Warehouse> findByStatusOrderByCode(WarehouseStatus status);

    /** Đợi mọi người đang giữ khóa chia sẻ xong rồi mới đổi kho (tính năng 3, R8). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Warehouse w where w.id = :id")
    Optional<Warehouse> lockForUpdate(@Param("id") Long id);

    /** Số người được phân ở mỗi kho, một truy vấn cho cả trang. Mỗi dòng: [warehouse_id, count]. */
    @Query(value = """
            select warehouse_id, count(*) from warehouse_assignment
            where warehouse_id in (:ids) group by warehouse_id
            """, nativeQuery = true)
    List<Object[]> countMembers(@Param("ids") Collection<Long> warehouseIds);
}
