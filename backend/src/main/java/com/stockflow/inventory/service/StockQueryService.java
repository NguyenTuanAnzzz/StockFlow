package com.stockflow.inventory.service;

import com.stockflow.catalog.service.CatalogSearch;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.inventory.domain.Stock;
import com.stockflow.inventory.dto.StockView;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.repository.WarehouseRepository;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đọc tồn kho trong phạm vi kho của người gọi (FR-034, FR-035). Ghi tồn kho chỉ ở StockPostingService. */
@Service
public class StockQueryService {

    public static final int MAX_PAGE_SIZE = 100;
    /** Bằng số dòng tối đa của một phiếu: form phiếu hỏi tồn của mọi dòng trong một lần gọi. */
    public static final int MAX_SKU_IDS = 200;

    private final StockRepository stock;
    private final WarehouseRepository warehouses;
    private final WarehouseAccessService warehouseAccess;

    public StockQueryService(StockRepository stock, WarehouseRepository warehouses,
            WarehouseAccessService warehouseAccess) {
        this.stock = stock;
        this.warehouses = warehouses;
        this.warehouseAccess = warehouseAccess;
    }

    /** null hoặc danh sách rỗng nghĩa là không lọc theo tiêu chí đó. */
    public record StockFilter(String q, Long warehouseId, List<Long> skuIds) {
    }

    /** Sắp theo mã SKU rồi mã kho, để tồn của cùng một SKU ở các kho nằm cạnh nhau. */
    @Transactional(readOnly = true)
    public Page<StockView> list(Caller caller, StockFilter filter, int page, int size) {
        if (filter.skuIds() != null && filter.skuIds().size() > MAX_SKU_IDS) {
            throw ApiException.fieldError(ErrorCode.VALIDATION_FAILED, "skuId",
                    "Chỉ hỏi được tối đa " + MAX_SKU_IDS + " SKU mỗi lần");
        }
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("sku.code", "warehouse.code"));

        Specification<Stock> spec = toSpecification(filter);
        if (filter.warehouseId() != null) {
            warehouseAccess.requireReadable(caller, filter.warehouseId());
            if (!warehouses.existsById(filter.warehouseId())) {
                throw new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND);
            }
            spec = spec.and((root, query, cb) -> cb.equal(root.get("id").get("warehouseId"), filter.warehouseId()));
        } else if (!warehouseAccess.seesAllWarehouses(caller)) {
            List<Long> warehouseIds = warehouseAccess.accessibleWarehouseIds(caller);
            if (warehouseIds.isEmpty()) {
                return Page.empty(pageable);
            }
            spec = spec.and((root, query, cb) -> root.get("id").get("warehouseId").in(warehouseIds));
        }
        return stock.findAll(spec, pageable).map(StockView::of);
    }

    private static Specification<Stock> toSpecification(StockFilter filter) {
        Specification<Stock> spec = (root, query, cb) -> cb.conjunction();
        for (String word : CatalogSearch.words(filter.q())) {
            spec = spec.and((root, query, cb) -> cb.or(
                    CatalogSearch.contains(cb, root.get("sku").get("searchText"), word),
                    CatalogSearch.contains(cb, root.get("sku").get("product").get("searchText"), word)));
        }
        if (filter.skuIds() != null && !filter.skuIds().isEmpty()) {
            spec = spec.and((root, query, cb) -> root.get("id").get("skuId").in(filter.skuIds()));
        }
        return spec;
    }
}
