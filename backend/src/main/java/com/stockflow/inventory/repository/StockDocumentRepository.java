package com.stockflow.inventory.repository;

import com.stockflow.inventory.domain.StockDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StockDocumentRepository
        extends JpaRepository<StockDocument, Long>, JpaSpecificationExecutor<StockDocument> {
}
