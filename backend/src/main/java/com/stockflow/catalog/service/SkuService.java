package com.stockflow.catalog.service;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.catalog.domain.Product;
import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.dto.CreateSkuRequest;
import com.stockflow.catalog.dto.SkuView;
import com.stockflow.catalog.dto.UpdateSkuRequest;
import com.stockflow.catalog.repository.ProductRepository;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import jakarta.persistence.criteria.Path;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** SKU của sản phẩm (US3, FR-016 đến FR-021, FR-023). Quyền ghi chỉ MANAGER, chặn ở SecurityConfig. */
@Service
public class SkuService {

    public static final int MAX_PAGE_SIZE = 100;

    private final SkuRepository skus;
    private final ProductRepository products;
    private final List<SkuUsageCheck> usageChecks;
    private final UserRefLookup userRefs;
    private final Clock clock;

    public SkuService(SkuRepository skus, ProductRepository products, List<SkuUsageCheck> usageChecks,
            UserRefLookup userRefs, Clock clock) {
        this.skus = skus;
        this.products = products;
        this.usageChecks = usageChecks;
        this.userRefs = userRefs;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. */
    public record SkuFilter(String q, CatalogStatus status, Boolean usable, Long productId) {
    }

    @Transactional(readOnly = true)
    public Page<SkuView> list(SkuFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("code"));
        Page<Sku> result = skus.findAll(toSpecification(filter), pageable);
        return new PageImpl<>(toViews(result.getContent()), pageable, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SkuView get(Long id) {
        return toView(load(id));
    }

    @Transactional(readOnly = true)
    public List<SkuView> ofProduct(Long productId) {
        return toViews(skus.findByProductIdOrderByCode(productId));
    }

    @Transactional
    public SkuView create(Long actorId, Long productId, CreateSkuRequest request) {
        Product product = products.findLockedById(productId)
                .orElseThrow(() -> new ApiException(ErrorCode.PRODUCT_NOT_FOUND));
        requireCodeFree(request.code());
        Sku sku = Sku.create(product, request.code(), request.variant(), request.unit());
        sku.markCreated(actorId, clock.instant());
        // flush ngay để hai người tạo cùng mã song song thì người sau nhận 409 trong request này (SC-005)
        return toView(skus.saveAndFlush(sku));
    }

    @Transactional
    public SkuView update(Long actorId, Long id, UpdateSkuRequest request) {
        Sku sku = lock(id);
        if (!Objects.equals(sku.getVersion(), request.version())) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        boolean codeChanged = !sku.getCode().equals(request.code());
        boolean unitChanged = !sku.getUnit().equals(request.unit());
        if ((codeChanged || unitChanged) && isUsed(id)) {
            throw new ApiException(ErrorCode.SKU_IN_USE);
        }
        if (codeChanged) {
            requireCodeFree(request.code());
        }
        sku.edit(request.code(), request.variant(), request.unit());
        sku.markUpdated(actorId, clock.instant());
        return toView(skus.saveAndFlush(sku));
    }

    /** Xóa thật SKU chưa có chứng từ; mã được giải phóng để dùng lại (FR-020, clarify Q3). */
    @Transactional
    public void delete(Long id) {
        Sku sku = lock(id);
        if (isUsed(id)) {
            throw new ApiException(ErrorCode.SKU_IN_USE);
        }
        skus.delete(sku);
    }

    /** Đổi trạng thái; đang ở đúng trạng thái đó thì giữ nguyên (FR-021). */
    @Transactional
    public SkuView changeStatus(Long actorId, Long id, CatalogStatus status) {
        Sku sku = load(id);
        if (sku.getStatus() == status) {
            return toView(sku);
        }
        sku.changeStatus(status);
        sku.markUpdated(actorId, clock.instant());
        return toView(skus.saveAndFlush(sku));
    }

    private Sku load(Long id) {
        return skus.findById(id).orElseThrow(() -> new ApiException(ErrorCode.SKU_NOT_FOUND));
    }

    private Sku lock(Long id) {
        return skus.lockForUpdate(id).orElseThrow(() -> new ApiException(ErrorCode.SKU_NOT_FOUND));
    }

    private boolean isUsed(Long skuId) {
        return usageChecks.stream().anyMatch(check -> check.isUsed(skuId));
    }

    private Set<Long> usedAmong(List<Long> skuIds) {
        Set<Long> used = new HashSet<>();
        if (!skuIds.isEmpty()) {
            usageChecks.forEach(check -> used.addAll(check.usedAmong(skuIds)));
        }
        return used;
    }

    private void requireCodeFree(String code) {
        if (skus.existsByCode(code)) {
            throw ApiException.fieldError(ErrorCode.SKU_CODE_TAKEN, "code",
                    ErrorCode.SKU_CODE_TAKEN.defaultMessage());
        }
    }

    private SkuView toView(Sku sku) {
        return toViews(List.of(sku)).get(0);
    }

    private List<SkuView> toViews(List<Sku> list) {
        Set<Long> userIds = new HashSet<>();
        list.forEach(s -> {
            userIds.add(s.getCreatedBy());
            userIds.add(s.getUpdatedBy());
        });
        Map<Long, UserRef> refs = userRefs.byIds(userIds);
        Set<Long> used = usedAmong(list.stream().map(Sku::getId).toList());
        return list.stream()
                .map(s -> new SkuView(s.getId(), s.getProduct().getId(), s.getProduct().getName(), s.getCode(),
                        s.getVariant(), s.getUnit(), s.getStatus(), s.isUsable(), used.contains(s.getId()), s.getVersion(),
                        UserRefLookup.pick(refs, s.getCreatedBy()), s.getCreatedAt(),
                        UserRefLookup.pick(refs, s.getUpdatedBy()), s.getUpdatedAt()))
                .toList();
    }

    private static Specification<Sku> toSpecification(SkuFilter filter) {
        Specification<Sku> spec = (root, query, cb) -> cb.conjunction();
        for (String word : CatalogSearch.words(filter.q())) {
            spec = spec.and((root, query, cb) -> cb.or(
                    CatalogSearch.contains(cb, root.get("searchText"), word),
                    CatalogSearch.contains(cb, root.get("product").get("searchText"), word)));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        if (filter.usable() != null) {
            spec = spec.and((root, query, cb) -> {
                Path<CatalogStatus> own = root.get("status");
                Path<CatalogStatus> parent = root.get("product").get("status");
                return filter.usable()
                        ? cb.and(cb.equal(own, CatalogStatus.ACTIVE), cb.equal(parent, CatalogStatus.ACTIVE))
                        : cb.or(cb.equal(own, CatalogStatus.INACTIVE), cb.equal(parent, CatalogStatus.INACTIVE));
            });
        }
        if (filter.productId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("product").get("id"), filter.productId()));
        }
        return spec;
    }
}
