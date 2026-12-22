package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockTransfer;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockTransferRepository
        extends JpaRepository<StockTransfer, Long>, JpaSpecificationExecutor<StockTransfer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from StockTransfer t where t.id = :id")
    Optional<StockTransfer> lockForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"fromWarehouse", "toWarehouse", "lines.sku.product"})
    Optional<StockTransfer> findWithLinesById(Long id);

    @Query(value = "select nextval('transfer_number_seq')", nativeQuery = true)
    long nextTransferNumber();
}
