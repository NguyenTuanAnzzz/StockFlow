package com.stockflow.warehouse.repository;

import com.stockflow.warehouse.domain.Warehouse;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long>, JpaSpecificationExecutor<Warehouse> {

    /** @param normalizedCode mã đã trim và viết hoa */
    boolean existsByCode(String normalizedCode);

    /** Số người được phân ở mỗi kho, một truy vấn cho cả trang. Mỗi dòng: [warehouse_id, count]. */
    @Query(value = """
            select warehouse_id, count(*) from warehouse_assignment
            where warehouse_id in (:ids) group by warehouse_id
            """, nativeQuery = true)
    List<Object[]> countMembers(@Param("ids") Collection<Long> warehouseIds);
}
