package com.stockflow.audit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/** Bảng security_event, chỉ ghi thêm (FR-030). Không có setter. */
@Entity
@Immutable
@Table(name = "security_event")
public class SecurityEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private SecurityEventType type;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "target_user_id")
    private Long targetUserId;

    @Column(name = "target_email", length = 254)
    private String targetEmail;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(length = 255)
    private String detail;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    protected SecurityEvent() {
    }

    public SecurityEvent(SecurityEventType type, Long actorId, Long targetUserId, String targetEmail,
            String ipAddress, String detail, Instant occurredAt) {
        this.type = type;
        this.actorId = actorId;
        this.targetUserId = targetUserId;
        this.targetEmail = truncate(targetEmail, 254);
        this.ipAddress = truncate(ipAddress, 45);
        this.detail = truncate(detail, 255);
        this.occurredAt = occurredAt;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    public Long getId() {
        return id;
    }

    public SecurityEventType getType() {
        return type;
    }

    public Long getActorId() {
        return actorId;
    }

    public Long getTargetUserId() {
        return targetUserId;
    }

    public String getTargetEmail() {
        return targetEmail;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public String getDetail() {
        return detail;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
