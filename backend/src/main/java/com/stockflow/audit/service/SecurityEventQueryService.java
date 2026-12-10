package com.stockflow.audit.service;

import com.stockflow.audit.domain.SecurityEvent;
import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.dto.SecurityEventView;
import com.stockflow.audit.repository.SecurityEventRepository;
import com.stockflow.common.api.PageResponse;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.repository.AppUserRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tra cứu nhật ký bảo mật (FR-029). Chỉ đọc: nhật ký không sửa, không xóa được (FR-030). */
@Service
public class SecurityEventQueryService {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 100;

    private final SecurityEventRepository events;
    private final AppUserRepository users;

    public SecurityEventQueryService(SecurityEventRepository events, AppUserRepository users) {
        this.events = events;
        this.users = users;
    }

    /**
     * Bộ lọc; null nghĩa là không lọc. userId khớp cả người thực hiện lẫn người bị tác động, để Admin thấy
     * mọi sự kiện liên quan tới một người (US6.6). Khoảng thời gian là [from, to).
     */
    public record EventFilter(Long userId, SecurityEventType type, Instant from, Instant to) {
    }

    @Transactional(readOnly = true)
    public PageResponse<SecurityEventView> search(EventFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize,
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        Page<SecurityEvent> result = events.findAll(toSpecification(filter), pageable);

        Set<Long> ids = new HashSet<>();
        for (SecurityEvent e : result) {
            if (e.getActorId() != null) {
                ids.add(e.getActorId());
            }
            if (e.getTargetUserId() != null) {
                ids.add(e.getTargetUserId());
            }
        }
        Map<Long, String> emails = users.findAllById(ids).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getEmail));
        return PageResponse.of(result, e -> SecurityEventView.from(e, emails));
    }

    private static Specification<SecurityEvent> toSpecification(EventFilter filter) {
        Specification<SecurityEvent> spec = (root, query, cb) -> cb.conjunction();
        if (filter.userId() != null) {
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.equal(root.get("actorId"), filter.userId()),
                    cb.equal(root.get("targetUserId"), filter.userId())));
        }
        if (filter.type() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), filter.type()));
        }
        if (filter.from() != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), filter.from()));
        }
        if (filter.to() != null) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("occurredAt"), filter.to()));
        }
        return spec;
    }
}
