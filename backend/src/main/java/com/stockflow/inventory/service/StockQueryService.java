package com.stockflow.inventory.service;

import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.catalog.service.CatalogSearch;
import com.stockflow.common.api.PageResponse;
import com.stockflow.common.config.BusinessTime;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import com.stockflow.inventory.domain.Stock;
import com.stockflow.inventory.dto.DocumentRef;
import com.stockflow.inventory.dto.LedgerView;
import com.stockflow.inventory.dto.StockView;
import com.stockflow.inventory.dto.TransferLedgerRef;
import com.stockflow.inventory.dto.WarehouseRef;
import com.stockflow.inventory.repository.LedgerRow;
import com.stockflow.inventory.repository.StockLedgerRepository;
import com.stockflow.inventory.repository.StockRepository;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.repository.WarehouseRepository;
import com.stockflow.warehouse.service.WarehouseAccessService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Đọc tồn kho và thẻ kho trong phạm vi kho của người gọi (FR-034 đến FR-036). Ghi tồn kho chỉ ở StockPostingService. */
@Service
public class StockQueryService {

    public static final int MAX_PAGE_SIZE = 100;
    /** Bằng số dòng tối đa của một phiếu: form phiếu hỏi tồn của mọi dòng trong một lần gọi. */
    public static final int MAX_SKU_IDS = 200;

    /** Khoảng ngày khi không giới hạn, và cũng là giới hạn cho ngày quá xa mà database không lưu được. */
    private static final LocalDate FIRST_DAY = LocalDate.of(1970, 1, 1);
    private static final LocalDate LAST_DAY = LocalDate.of(9999, 12, 31);

    private final StockRepository stock;
    private final StockLedgerRepository ledger;
    private final SkuRepository skus;
    private final WarehouseRepository warehouses;
    private final WarehouseAccessService warehouseAccess;
    private final UserRefLookup userRefs;

    public StockQueryService(StockRepository stock, StockLedgerRepository ledger, SkuRepository skus,
            WarehouseRepository warehouses, WarehouseAccessService warehouseAccess, UserRefLookup userRefs) {
        this.stock = stock;
        this.ledger = ledger;
        this.skus = skus;
        this.warehouses = warehouses;
        this.warehouseAccess = warehouseAccess;
        this.userRefs = userRefs;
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
        PageRequest pageable = pageRequest(page, size).withSort(Sort.by("sku.code", "warehouse.code"));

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

    /**
     * Thẻ kho của một SKU ở một kho (FR-036). from, to là ngày xác nhận theo giờ Việt Nam, gồm cả hai đầu; null là không
     * giới hạn. REPEATABLE_READ để các con số khớp nhau dù có phiếu được xác nhận giữa các truy vấn.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public LedgerView ledger(Caller caller, Long warehouseId, Long skuId, LocalDate from, LocalDate to, int page,
            int size) {
        warehouseAccess.requireReadable(caller, warehouseId);
        Warehouse warehouse = warehouses.findById(warehouseId)
                .orElseThrow(() -> new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND));
        Sku sku = skus.findById(skuId).orElseThrow(() -> new ApiException(ErrorCode.SKU_NOT_FOUND));
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.fieldError(ErrorCode.VALIDATION_FAILED, "to",
                    "Ngày kết thúc phải từ ngày bắt đầu trở đi");
        }
        Instant start = startOfDay(from == null ? FIRST_DAY : from);
        Instant until = startOfDay((to == null ? LAST_DAY : withinRange(to)).plusDays(1));

        Page<LedgerRow> rows = ledger.findRows(warehouseId, skuId, start, until, pageRequest(page, size));
        Map<Long, UserRef> users = userRefs.byIds(
                rows.getContent().stream().map(LedgerRow::confirmedBy).collect(Collectors.toSet()));
        long current = stock.findQuantities(warehouseId, List.of(skuId)).stream()
                .mapToLong(row -> ((Number) row[1]).longValue()).findFirst().orElse(0);
        return new LedgerView(WarehouseRef.of(warehouse), LedgerView.SkuRef.of(sku), current,
                ledger.findBalanceBefore(warehouseId, skuId, start).orElse(0L),
                ledger.findBalanceBefore(warehouseId, skuId, until).orElse(0L),
                PageResponse.of(rows, row -> entry(row, users)));
    }

    private static LedgerView.Entry entry(LedgerRow row, Map<Long, UserRef> users) {
        DocumentRef document = row.documentId() == null ? null
                : new DocumentRef(row.documentId(), row.documentCode(), row.kind(), row.status());
        TransferLedgerRef transfer = row.transferId() == null ? null
                : new TransferLedgerRef(row.transferId(), row.transferCode(), row.leg(), new WarehouseRef(
                        row.otherWarehouseId(), row.otherWarehouseCode(), row.otherWarehouseName()));
        return new LedgerView.Entry(row.id(), row.change(), row.balanceAfter(), document, row.reason(), transfer,
                UserRefLookup.pick(users, row.confirmedBy()), row.confirmedAt());
    }

    private static Instant startOfDay(LocalDate day) {
        return withinRange(day).atStartOfDay(BusinessTime.ZONE).toInstant();
    }

    private static LocalDate withinRange(LocalDate day) {
        if (day.isBefore(FIRST_DAY)) {
            return FIRST_DAY;
        }
        return day.isAfter(LAST_DAY) ? LAST_DAY : day;
    }

    private static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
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
