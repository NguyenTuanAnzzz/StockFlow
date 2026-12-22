package com.stockflow.catalog.service;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.catalog.domain.Product;
import com.stockflow.catalog.domain.Sku;
import com.stockflow.catalog.dto.CreateProductRequest;
import com.stockflow.catalog.dto.ProductView;
import com.stockflow.catalog.dto.SkuView;
import com.stockflow.catalog.dto.UpdateProductRequest;
import com.stockflow.catalog.repository.ProductRepository;
import com.stockflow.catalog.repository.SkuRepository;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.Clock;
import java.util.HashMap;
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

/** Sản phẩm (US3, FR-015, FR-020, FR-021, FR-023). Quyền ghi chỉ MANAGER, chặn ở SecurityConfig. */
@Service
public class ProductService {

    public static final int MAX_PAGE_SIZE = 100;

    private final ProductRepository products;
    private final SkuRepository skus;
    private final SkuService skuService;
    private final UserRefLookup userRefs;
    private final Clock clock;

    public ProductService(ProductRepository products, SkuRepository skus, SkuService skuService,
            UserRefLookup userRefs, Clock clock) {
        this.products = products;
        this.skus = skus;
        this.skuService = skuService;
        this.userRefs = userRefs;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. */
    public record ProductFilter(String q, CatalogStatus status) {
    }

    /** Sắp theo tên; tên có thể trùng nên thêm id để thứ tự giữa các trang không đổi. */
    @Transactional(readOnly = true)
    public Page<ProductView> list(ProductFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("name", "id"));
        Page<Product> result = products.findAll(toSpecification(filter), pageable);
        return new PageImpl<>(toViews(result.getContent()), pageable, result.getTotalElements());
    }

    /** Chi tiết, kèm mọi SKU của sản phẩm. */
    @Transactional(readOnly = true)
    public ProductView get(Long id) {
        Product product = load(id);
        return toView(product, skuService.ofProduct(id));
    }

    @Transactional
    public ProductView create(Long actorId, CreateProductRequest request) {
        Product product = Product.create(request.name(), request.description());
        product.markCreated(actorId, clock.instant());
        return toView(products.saveAndFlush(product), null);
    }

    @Transactional
    public ProductView update(Long actorId, Long id, UpdateProductRequest request) {
        Product product = load(id);
        if (!Objects.equals(product.getVersion(), request.version())) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        product.edit(request.name(), request.description());
        product.markUpdated(actorId, clock.instant());
        return toView(products.saveAndFlush(product), null);
    }

    /** Chỉ xóa được sản phẩm chưa có SKU nào (FR-020). */
    @Transactional
    public void delete(Long id) {
        Product product = products.findLockedById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.PRODUCT_NOT_FOUND));
        if (skus.existsByProductId(id)) {
            throw new ApiException(ErrorCode.PRODUCT_HAS_SKUS);
        }
        products.delete(product);
    }

    /**
     * Đổi trạng thái; đang ở đúng trạng thái đó thì giữ nguyên. Không sửa từng SKU: SKU tự thành không dùng được
     * vì usable tính theo cả sản phẩm (FR-021, research R9).
     */
    @Transactional
    public ProductView changeStatus(Long actorId, Long id, CatalogStatus status) {
        Product product = load(id);
        if (product.getStatus() == status) {
            return toView(product, null);
        }
        product.changeStatus(status);
        product.markUpdated(actorId, clock.instant());
        return toView(products.saveAndFlush(product), null);
    }

    private Product load(Long id) {
        return products.findById(id).orElseThrow(() -> new ApiException(ErrorCode.PRODUCT_NOT_FOUND));
    }

    private ProductView toView(Product product, List<SkuView> skuViews) {
        ProductView v = toViews(List.of(product)).get(0);
        return new ProductView(v.id(), v.name(), v.description(), v.status(), v.skuCount(), v.version(),
                v.createdBy(), v.createdAt(), v.updatedBy(), v.updatedAt(), skuViews);
    }

    /** Ghép số SKU và tên người tạo, người sửa bằng hai truy vấn cho cả danh sách. */
    private List<ProductView> toViews(List<Product> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : skus.countByProductIds(list.stream().map(Product::getId).toList())) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        Set<Long> userIds = new HashSet<>();
        list.forEach(p -> {
            userIds.add(p.getCreatedBy());
            userIds.add(p.getUpdatedBy());
        });
        Map<Long, UserRef> refs = userRefs.byIds(userIds);
        return list.stream()
                .map(p -> new ProductView(p.getId(), p.getName(), p.getDescription(), p.getStatus(),
                        counts.getOrDefault(p.getId(), 0L), p.getVersion(),
                        UserRefLookup.pick(refs, p.getCreatedBy()), p.getCreatedAt(),
                        UserRefLookup.pick(refs, p.getUpdatedBy()), p.getUpdatedAt(), null))
                .toList();
    }

    private static Specification<Product> toSpecification(ProductFilter filter) {
        Specification<Product> spec = (root, query, cb) -> cb.conjunction();
        List<String> words = CatalogSearch.words(filter.q());
        if (!words.isEmpty()) {
            spec = spec.and(matches(words));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        return spec;
    }

    /** Mọi từ nằm trong tên sản phẩm, hoặc có một SKU mà mọi từ nằm trong SKU đó hay tên sản phẩm (FR-023). */
    private static Specification<Product> matches(List<String> words) {
        return (root, query, cb) -> {
            Predicate inName = cb.and(words.stream()
                    .map(word -> CatalogSearch.contains(cb, root.get("searchText"), word))
                    .toArray(Predicate[]::new));
            Subquery<Long> matching = query.subquery(Long.class);
            Root<Sku> sku = matching.from(Sku.class);
            matching.select(sku.get("id")).where(
                    cb.equal(sku.get("product"), root),
                    cb.and(words.stream()
                            .map(word -> cb.or(CatalogSearch.contains(cb, sku.get("searchText"), word),
                                    CatalogSearch.contains(cb, root.get("searchText"), word)))
                            .toArray(Predicate[]::new)));
            return cb.or(inName, cb.exists(matching));
        };
    }
}
