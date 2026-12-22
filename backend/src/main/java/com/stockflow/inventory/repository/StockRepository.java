package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.Stock;
import com.stockflow.inventory.domain.StockId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Khóa và ghi bằng SQL thuần để luôn đọc số mới nhất từ database, không lấy bản cũ trong bộ nhớ Hibernate.
 * Các hàm ghi chỉ dành cho StockPostingService (research R2).
 */
public interface StockRepository extends Repository<Stock, StockId> {

    /** Trang tồn kho: nạp sẵn SKU, sản phẩm, kho. Khai báo riêng hàm này để không kéo theo hàm xóa của Spring Data. */
    @EntityGraph(attributePaths = {"sku.product", "warehouse"})
    Page<Stock> findAll(Specification<Stock> spec, Pageable pageable);

    /** Giới hạn thời gian đợi khóa trong transaction hiện tại (research R4). */
    @Query(value = "select set_config('lock_timeout', '5s', true)", nativeQuery = true)
    String limitLockWait();

    /** Tồn hiện tại để hiển thị, không khóa. Mỗi dòng: [sku_id, quantity]. */
    @Query("select s.id.skuId, s.quantity from Stock s where s.id.warehouseId = :warehouseId and s.id.skuId in :skuIds")
    List<Object[]> findQuantities(@Param("warehouseId") Long warehouseId, @Param("skuIds") Collection<Long> skuIds);

    @Query("select count(s) from Stock s where s.id.warehouseId = :warehouseId and s.quantity > 0")
    long countInStock(@Param("warehouseId") Long warehouseId);

    /** Tạo dòng tồn 0 cho SKU chưa từng có ở kho, theo sku_id tăng dần. */
    @Modifying
    @Query(value = """
            insert into stock (warehouse_id, sku_id, quantity)
            select :warehouseId, id, 0 from sku where id in (:skuIds) order by id
            on conflict do nothing
            """, nativeQuery = true)
    void createMissing(@Param("warehouseId") Long warehouseId, @Param("skuIds") Collection<Long> skuIds);

    /** Khóa để ghi theo sku_id tăng dần. Mỗi dòng: [sku_id, quantity]; SKU chưa có tồn thì không có dòng. */
    @Query(value = """
            select sku_id, quantity from stock
            where warehouse_id = :warehouseId and sku_id in (:skuIds)
            order by sku_id for update
            """, nativeQuery = true)
    List<Object[]> lockQuantities(@Param("warehouseId") Long warehouseId, @Param("skuIds") Collection<Long> skuIds);

    /** Ghi số tồn mới cho nhiều SKU trong một câu lệnh: quantities[i] là của skuIds[i]. Trả về số dòng đã ghi. */
    @Modifying
    @Query(value = """
            update stock s set quantity = v.quantity
            from unnest(cast(:skuIds as bigint[]), cast(:quantities as bigint[])) as v(sku_id, quantity)
            where s.warehouse_id = :warehouseId and s.sku_id = v.sku_id
            """, nativeQuery = true)
    int setQuantities(@Param("warehouseId") Long warehouseId, @Param("skuIds") Long[] skuIds,
            @Param("quantities") Long[] quantities);
}
