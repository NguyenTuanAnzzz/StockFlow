package com.stockflow.audit.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.stockflow.audit.domain.SecurityEvent;
import com.stockflow.audit.domain.SecurityEventType;
import java.time.Instant;
import java.util.Map;

/**
 * Một dòng nhật ký bảo mật cho Admin (contracts/auth-api.md SecurityEventView). Có IP nên chỉ Admin xem (FR-035).
 * actor null khi không có người thực hiện (ví dụ đăng nhập sai của người lạ).
 */
public record SecurityEventView(Long id, SecurityEventType type,
        @JsonInclude(JsonInclude.Include.ALWAYS) UserRef actor,
        @JsonInclude(JsonInclude.Include.ALWAYS) UserRef targetUser,
        String targetEmail, String ipAddress, String detail, Instant occurredAt) {

    public record UserRef(Long id, String email) {
    }

    /** emails: id → email của những người dùng có mặt trong trang kết quả. */
    public static SecurityEventView from(SecurityEvent event, Map<Long, String> emails) {
        return new SecurityEventView(event.getId(), event.getType(), ref(event.getActorId(), emails),
                ref(event.getTargetUserId(), emails), event.getTargetEmail(), event.getIpAddress(),
                event.getDetail(), event.getOccurredAt());
    }

    private static UserRef ref(Long id, Map<Long, String> emails) {
        return id == null ? null : new UserRef(id, emails.get(id));
    }
}
