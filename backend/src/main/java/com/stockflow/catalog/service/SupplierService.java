package com.stockflow.catalog.service;

import com.stockflow.catalog.domain.CatalogStatus;
import com.stockflow.catalog.domain.Supplier;
import com.stockflow.catalog.dto.CreateSupplierRequest;
import com.stockflow.catalog.dto.SupplierView;
import com.stockflow.catalog.dto.UpdateSupplierRequest;
import com.stockflow.catalog.repository.SupplierRepository;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import jakarta.persistence.criteria.Predicate;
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

/** Nhà cung cấp (US4, FR-024 đến FR-026). Quyền ghi chỉ MANAGER, chặn ở SecurityConfig. */
@Service
public class SupplierService {

    public static final int MAX_PAGE_SIZE = 100;

    private final SupplierRepository suppliers;
    private final UserRefLookup userRefs;
    private final Clock clock;

    public SupplierService(SupplierRepository suppliers, UserRefLookup userRefs, Clock clock) {
        this.suppliers = suppliers;
        this.userRefs = userRefs;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. */
    public record SupplierFilter(String q, CatalogStatus status) {
    }

    /** Sắp theo tên; tên được trùng nên thêm id để thứ tự giữa các trang không đổi. */
    @Transactional(readOnly = true)
    public Page<SupplierView> list(SupplierFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("name", "id"));
        Page<Supplier> result = suppliers.findAll(toSpecification(filter), pageable);
        return new PageImpl<>(toViews(result.getContent()), pageable, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SupplierView get(Long id) {
        return toView(load(id));
    }

    @Transactional
    public SupplierView create(Long actorId, CreateSupplierRequest request) {
        Supplier supplier = Supplier.create(request.name(), request.phone(), request.address());
        supplier.markCreated(actorId, clock.instant());
        return toView(suppliers.saveAndFlush(supplier));
    }

    @Transactional
    public SupplierView update(Long actorId, Long id, UpdateSupplierRequest request) {
        Supplier supplier = load(id);
        if (!Objects.equals(supplier.getVersion(), request.version())) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
        supplier.edit(request.name(), request.phone(), request.address());
        supplier.markUpdated(actorId, clock.instant());
        return toView(suppliers.saveAndFlush(supplier));
    }

    /** Đổi trạng thái; đang ở đúng trạng thái đó thì giữ nguyên. */
    @Transactional
    public SupplierView changeStatus(Long actorId, Long id, CatalogStatus status) {
        Supplier supplier = load(id);
        if (supplier.getStatus() == status) {
            return toView(supplier);
        }
        supplier.changeStatus(status);
        supplier.markUpdated(actorId, clock.instant());
        return toView(suppliers.saveAndFlush(supplier));
    }

    private Supplier load(Long id) {
        return suppliers.findById(id).orElseThrow(() -> new ApiException(ErrorCode.SUPPLIER_NOT_FOUND));
    }

    private SupplierView toView(Supplier supplier) {
        return toViews(List.of(supplier)).get(0);
    }

    /** Lấy tên người tạo, người sửa bằng một truy vấn cho cả danh sách. */
    private List<SupplierView> toViews(List<Supplier> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = new HashSet<>();
        list.forEach(s -> {
            userIds.add(s.getCreatedBy());
            userIds.add(s.getUpdatedBy());
        });
        Map<Long, UserRef> refs = userRefs.byIds(userIds);
        return list.stream()
                .map(s -> new SupplierView(s.getId(), s.getName(), s.getPhone(), s.getAddress(), s.getStatus(),
                        s.getVersion(), UserRefLookup.pick(refs, s.getCreatedBy()), s.getCreatedAt(),
                        UserRefLookup.pick(refs, s.getUpdatedBy()), s.getUpdatedAt()))
                .toList();
    }

    private static Specification<Supplier> toSpecification(SupplierFilter filter) {
        Specification<Supplier> spec = (root, query, cb) -> cb.conjunction();
        List<String> words = CatalogSearch.words(filter.q());
        if (!words.isEmpty()) {
            spec = spec.and(matches(words, CatalogSearch.phoneDigits(filter.q())));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        return spec;
    }

    /** Mọi từ nằm trong tên, hoặc cả từ khóa là một phần số điện thoại (FR-026). */
    private static Specification<Supplier> matches(List<String> words, String phoneDigits) {
        return (root, query, cb) -> {
            Predicate inName = cb.and(words.stream()
                    .map(word -> CatalogSearch.contains(cb, root.get("searchText"), word))
                    .toArray(Predicate[]::new));
            return phoneDigits.isEmpty() ? inName
                    : cb.or(inName, cb.like(root.get("phoneDigits"), "%" + phoneDigits + "%"));
        };
    }
}
