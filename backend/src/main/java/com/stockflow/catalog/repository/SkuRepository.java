package com.stockflow.catalog.repository;

import com.stockflow.catalog.domain.Sku;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Các hàm đọc nạp sẵn sản phẩm, vì SkuView luôn cần tên và trạng thái sản phẩm. */
public interface SkuRepository extends JpaRepository<Sku, Long>, JpaSpecificationExecutor<Sku> {

    /** @param normalizedCode mã đã trim và viết hoa */
    boolean existsByCode(String normalizedCode);

    boolean existsByProductId(Long productId);

    @Override
    @EntityGraph(attributePaths = "product")
    Optional<Sku> findById(Long id);

    @Override
    @EntityGraph(attributePaths = "product")
    Page<Sku> findAll(Specification<Sku> spec, Pageable pageable);

    @EntityGraph(attributePaths = "product")
    List<Sku> findByProductIdOrderByCode(Long productId);

    @EntityGraph(attributePaths = "product")
    List<Sku> findWithProductByIdIn(Collection<Long> ids);

    /** Khóa để ghi trước khi sửa hoặc xóa, để SKU không kịp lên phiếu giữa chừng (tính năng 3, research R8). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sku s where s.id = :id")
    Optional<Sku> lockForUpdate(@Param("id") Long id);

    /** Khóa chia sẻ khi đưa SKU lên phiếu, theo id tăng dần để hai phiếu không khóa chéo nhau. */
    @Query(value = "select id from sku where id in (:ids) order by id for share", nativeQuery = true)
    List<Long> lockForShare(@Param("ids") Collection<Long> ids);

    /** Số SKU của mỗi sản phẩm, một truy vấn cho cả trang. Mỗi dòng: [product_id, count]. */
    @Query("select s.product.id, count(s) from Sku s where s.product.id in :ids group by s.product.id")
    List<Object[]> countByProductIds(@Param("ids") Collection<Long> productIds);
}
