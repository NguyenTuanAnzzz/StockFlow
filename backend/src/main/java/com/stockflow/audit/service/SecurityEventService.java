package com.stockflow.audit.service;

import com.stockflow.audit.domain.SecurityEvent;
import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.repository.SecurityEventRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ghi nhật ký bảo mật. Chỉ có hàm ghi, không có sửa hay xóa (FR-030).
 * Không bao giờ nhận mật khẩu hay token làm tham số (FR-033): detail chỉ chứa mô tả ngắn.
 */
@Service
public class SecurityEventService {

    private final SecurityEventRepository repository;

    public SecurityEventService(SecurityEventRepository repository) {
        this.repository = repository;
    }

    /** Ghi trong transaction hiện tại: sự kiện rollback cùng thao tác nếu thao tác thất bại. */
    @Transactional
    public void record(Entry entry) {
        repository.save(entry.toEntity());
    }

    /**
     * Ghi trong transaction riêng, dùng cho sự kiện phải giữ lại kể cả khi request kết thúc bằng lỗi
     * (ví dụ LOGIN_FAILED: request trả 401 nhưng sự kiện vẫn phải được lưu).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordIndependently(Entry entry) {
        repository.save(entry.toEntity());
    }

    /** Dữ liệu một sự kiện. Dùng các hàm with* để điền phần cần thiết. */
    public record Entry(SecurityEventType type, Long actorId, Long targetUserId, String targetEmail,
            String ipAddress, String detail) {

        public static Entry of(SecurityEventType type) {
            return new Entry(type, null, null, null, null, null);
        }

        public Entry actor(Long actorId) {
            return new Entry(type, actorId, targetUserId, targetEmail, ipAddress, detail);
        }

        public Entry target(Long targetUserId) {
            return new Entry(type, actorId, targetUserId, targetEmail, ipAddress, detail);
        }

        public Entry targetEmail(String targetEmail) {
            return new Entry(type, actorId, targetUserId, targetEmail, ipAddress, detail);
        }

        public Entry ip(String ipAddress) {
            return new Entry(type, actorId, targetUserId, targetEmail, ipAddress, detail);
        }

        public Entry detail(String detail) {
            return new Entry(type, actorId, targetUserId, targetEmail, ipAddress, detail);
        }

        SecurityEvent toEntity() {
            return new SecurityEvent(type, actorId, targetUserId, targetEmail, ipAddress, detail, Instant.now());
        }
    }
}
