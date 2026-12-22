package com.stockflow.warehouse.service;

import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.common.persistence.UserRef;
import com.stockflow.common.persistence.UserRefLookup;
import com.stockflow.security.Caller;
import com.stockflow.warehouse.domain.Warehouse;
import com.stockflow.warehouse.domain.WarehouseAssignment;
import com.stockflow.warehouse.domain.WarehouseStatus;
import com.stockflow.warehouse.dto.CreateWarehouseRequest;
import com.stockflow.warehouse.dto.UpdateWarehouseRequest;
import com.stockflow.warehouse.dto.WarehouseView;
import com.stockflow.warehouse.repository.WarehouseRepository;
import java.time.Clock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin tạo và quản lý kho (US1, FR-001 đến FR-005). Đọc kho dùng chung cho mọi vai trò, theo phạm vi:
 * Quản lý kho và Nhân viên kho chỉ thấy kho được phân (US2, FR-009, FR-010).
 */
@Service
public class WarehouseService {

    public static final int MAX_PAGE_SIZE = 100;

    private final WarehouseRepository warehouses;
    private final List<WarehouseClosingCheck> closingChecks;
    private final UserRefLookup userRefs;
    private final WarehouseAccessService access;
    private final Clock clock;

    public WarehouseService(WarehouseRepository warehouses, List<WarehouseClosingCheck> closingChecks,
            UserRefLookup userRefs, WarehouseAccessService access, Clock clock) {
        this.warehouses = warehouses;
        this.closingChecks = closingChecks;
        this.userRefs = userRefs;
        this.access = access;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. */
    public record WarehouseFilter(String q, WarehouseStatus status) {
    }

    @Transactional(readOnly = true)
    public Page<WarehouseView> list(Caller caller, WarehouseFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, Sort.by("code"));
        Specification<Warehouse> spec = toSpecification(filter);
        if (!access.seesAllWarehouses(caller)) {
            spec = spec.and(assignedTo(caller.id()));
        }
        Page<Warehouse> result = warehouses.findAll(spec, pageable);
        return new PageImpl<>(toViews(result.getContent()), pageable, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public WarehouseView get(Caller caller, Long id) {
        access.requireReadable(caller, id);
        return toView(load(id));
    }

    @Transactional
    public WarehouseView create(Long actorId, CreateWarehouseRequest request) {
        if (warehouses.existsByCode(request.code())) {
            throw codeTaken();
        }
        Warehouse warehouse = Warehouse.create(request.code(), request.name(), request.address());
        warehouse.markCreated(actorId, clock.instant());
        // flush ngay để vi phạm unique (hai Admin tạo cùng mã song song) thành 409 trong request này (SC-005)
        return toView(warehouses.saveAndFlush(warehouse));
    }

    @Transactional
    public WarehouseView update(Long actorId, Long id, UpdateWarehouseRequest request) {
        Warehouse warehouse = load(id);
        requireVersion(warehouse, request.version());
        warehouse.rename(request.name(), request.address());
        warehouse.markUpdated(actorId, clock.instant());
        return toView(warehouses.saveAndFlush(warehouse));
    }

    /** Ngừng hoạt động; đã ngừng thì giữ nguyên. Từ chối nếu còn hàng, phiếu nháp, hàng đang chuyển (FR-003a). */
    @Transactional
    public WarehouseView deactivate(Long actorId, Long id) {
        // Khóa kho trước khi hỏi, để không ai kịp tạo phiếu giữa lúc kiểm và lúc đổi trạng thái (tính năng 3, R8)
        Warehouse warehouse = warehouses.lockForUpdate(id)
                .orElseThrow(() -> new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND));
        if (!warehouse.isActive()) {
            return toView(warehouse);
        }
        List<String> blockers = closingChecks.stream()
                .flatMap(check -> check.blockers(id).stream())
                .toList();
        if (!blockers.isEmpty()) {
            throw new ApiException(ErrorCode.WAREHOUSE_NOT_EMPTY,
                    ErrorCode.WAREHOUSE_NOT_EMPTY.defaultMessage() + ": " + String.join("; ", blockers));
        }
        return changeStatus(actorId, warehouse, WarehouseStatus.INACTIVE);
    }

    /** Mở lại hoạt động; đang hoạt động thì giữ nguyên. */
    @Transactional
    public WarehouseView activate(Long actorId, Long id) {
        Warehouse warehouse = load(id);
        if (warehouse.isActive()) {
            return toView(warehouse);
        }
        return changeStatus(actorId, warehouse, WarehouseStatus.ACTIVE);
    }

    private WarehouseView changeStatus(Long actorId, Warehouse warehouse, WarehouseStatus status) {
        warehouse.changeStatus(status);
        warehouse.markUpdated(actorId, clock.instant());
        return toView(warehouses.saveAndFlush(warehouse));
    }

    private Warehouse load(Long id) {
        return warehouses.findById(id).orElseThrow(() -> new ApiException(ErrorCode.WAREHOUSE_NOT_FOUND));
    }

    /** Client sửa trên bản đã cũ thì từ chối thay vì ghi đè thay đổi của người khác (FR-028). */
    private static void requireVersion(Warehouse warehouse, Long clientVersion) {
        if (!Objects.equals(warehouse.getVersion(), clientVersion)) {
            throw new ApiException(ErrorCode.STALE_DATA);
        }
    }

    private static ApiException codeTaken() {
        return ApiException.fieldError(ErrorCode.WAREHOUSE_CODE_TAKEN, "code",
                ErrorCode.WAREHOUSE_CODE_TAKEN.defaultMessage());
    }

    WarehouseView toView(Warehouse warehouse) {
        return toViews(List.of(warehouse)).get(0);
    }

    /** Ghép số người được phân và tên người tạo, người sửa bằng hai truy vấn cho cả danh sách. */
    List<WarehouseView> toViews(List<Warehouse> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> members = new HashMap<>();
        for (Object[] row : warehouses.countMembers(list.stream().map(Warehouse::getId).toList())) {
            members.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        Set<Long> userIds = new HashSet<>();
        list.forEach(w -> {
            userIds.add(w.getCreatedBy());
            userIds.add(w.getUpdatedBy());
        });
        Map<Long, UserRef> refs = userRefs.byIds(userIds);
        return list.stream()
                .map(w -> new WarehouseView(w.getId(), w.getCode(), w.getName(), w.getAddress(), w.getStatus(),
                        members.getOrDefault(w.getId(), 0L), w.getVersion(),
                        UserRefLookup.pick(refs, w.getCreatedBy()), w.getCreatedAt(),
                        UserRefLookup.pick(refs, w.getUpdatedBy()), w.getUpdatedAt()))
                .toList();
    }

    private static Specification<Warehouse> toSpecification(WarehouseFilter filter) {
        Specification<Warehouse> spec = (root, query, cb) -> cb.conjunction();
        if (filter.q() != null && !filter.q().isBlank()) {
            String term = escapeLike(filter.q().strip());
            String codePattern = "%" + term.toUpperCase(Locale.ROOT) + "%";
            String namePattern = "%" + term.toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(root.get("code"), codePattern, '\\'),
                    cb.like(cb.lower(root.get("name")), namePattern, '\\')));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        return spec;
    }

    /** Lọc trong chính câu truy vấn (kể cả câu đếm của phân trang), không lấy hết rồi lọc ở Java (research R1). */
    private static Specification<Warehouse> assignedTo(Long userId) {
        return (root, query, cb) -> {
            Subquery<Long> assigned = query.subquery(Long.class);
            Root<WarehouseAssignment> a = assigned.from(WarehouseAssignment.class);
            assigned.select(a.get("id").get("warehouseId")).where(cb.equal(a.get("id").get("userId"), userId));
            return root.get("id").in(assigned);
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
