package com.stockflow.user.service;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.service.SecurityEventService;
import com.stockflow.audit.service.SecurityEventService.Entry;
import com.stockflow.auth.service.RefreshTokenService;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import com.stockflow.user.domain.AppUser;
import com.stockflow.user.domain.AssignableRole;
import com.stockflow.user.domain.EmailNormalizer;
import com.stockflow.user.domain.PasswordPolicy;
import com.stockflow.user.domain.Role;
import com.stockflow.user.domain.UserStatus;
import com.stockflow.user.repository.AppUserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Admin quản lý tài khoản (US2). Mọi thao tác lên tài khoản Admin bị chặn bằng ADMIN_PROTECTED (FR-020, research R8).
 * Không bao giờ ghi mật khẩu tạm vào log hay nhật ký (FR-033).
 */
@Service
public class UserAdminService {

    public static final Duration TEMP_PASSWORD_TTL = Duration.ofDays(7);
    public static final int MAX_PAGE_SIZE = 100;

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokens;
    private final SecurityEventService securityEvents;
    private final Clock clock;

    public UserAdminService(AppUserRepository users, PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokens, SecurityEventService securityEvents, Clock clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.securityEvents = securityEvents;
        this.clock = clock;
    }

    /** Bộ lọc danh sách; null nghĩa là không lọc theo tiêu chí đó. */
    public record UserFilter(String q, Role role, UserStatus status) {
    }

    @Transactional(readOnly = true)
    public Page<AppUser> list(UserFilter filter, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return users.findAll(toSpecification(filter), pageable);
    }

    @Transactional(readOnly = true)
    public AppUser get(Long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
    }

    @Transactional
    public AppUser create(Long actorId, String rawEmail, String fullName, AssignableRole role,
            String temporaryPassword, String ipAddress) {
        String email = EmailNormalizer.normalize(rawEmail);
        PasswordPolicy.check(temporaryPassword);
        if (users.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_TAKEN);
        }

        AppUser user = AppUser.create(email, passwordEncoder.encode(temporaryPassword), fullName, role.toRole(),
                actorId, tempPasswordExpiry());
        try {
            // Hai request cùng email chạy song song: cả hai qua được existsByEmail, ràng buộc UNIQUE chặn request sau
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException(ErrorCode.EMAIL_TAKEN);
        }

        securityEvents.record(Entry.of(SecurityEventType.USER_CREATED)
                .actor(actorId).target(user.getId()).targetEmail(email).ip(ipAddress)
                .detail(role.name()));
        return user;
    }

    @Transactional
    public AppUser changeRole(Long actorId, Long userId, AssignableRole newRole, String ipAddress) {
        AppUser user = loadNonAdmin(userId);
        Role from = user.getRole();
        Role to = newRole.toRole();
        if (from == to) {
            return user;
        }
        user.changeRole(to);
        users.save(user);
        // Vai trò mới có hiệu lực ở lần làm mới phiên kế tiếp (refresh đọc vai trò từ database, research R4)
        securityEvents.record(Entry.of(SecurityEventType.ROLE_CHANGED)
                .actor(actorId).target(user.getId()).targetEmail(user.getEmail()).ip(ipAddress)
                .detail(from.name() + " → " + to.name()));
        return user;
    }

    @Transactional
    public AppUser resetPassword(Long actorId, Long userId, String temporaryPassword, String ipAddress) {
        AppUser user = loadNonAdmin(userId);
        PasswordPolicy.check(temporaryPassword);

        user.changePassword(passwordEncoder.encode(temporaryPassword));
        user.requirePasswordChange(tempPasswordExpiry()); // đồng thời bỏ tạm chặn đăng nhập (FR-016)
        users.save(user);
        refreshTokens.revokeAll(user.getId());

        securityEvents.record(Entry.of(SecurityEventType.PASSWORD_RESET)
                .actor(actorId).target(user.getId()).targetEmail(user.getEmail()).ip(ipAddress));
        return user;
    }

    /**
     * Khóa tài khoản (FR-018, FR-019): không đăng nhập được, mọi refresh token bị xóa nên phiên đang mở mất trong
     * tối đa 15 phút (hết hạn access token). Khóa lại tài khoản đã khóa thì không làm gì và không ghi thêm sự kiện.
     */
    @Transactional
    public AppUser lock(Long actorId, Long userId, String ipAddress) {
        AppUser user = loadNonAdmin(userId);
        if (user.isLocked()) {
            return user;
        }
        user.lock();
        users.save(user);
        refreshTokens.revokeAll(user.getId());
        securityEvents.record(Entry.of(SecurityEventType.USER_LOCKED)
                .actor(actorId).target(user.getId()).targetEmail(user.getEmail()).ip(ipAddress));
        return user;
    }

    /** Mở khóa: đăng nhập lại được; phiên cũ đã bị xóa lúc khóa nên không dùng lại được. */
    @Transactional
    public AppUser unlock(Long actorId, Long userId, String ipAddress) {
        AppUser user = loadNonAdmin(userId);
        if (!user.isLocked()) {
            return user;
        }
        user.unlock();
        users.save(user);
        securityEvents.record(Entry.of(SecurityEventType.USER_UNLOCKED)
                .actor(actorId).target(user.getId()).targetEmail(user.getEmail()).ip(ipAddress));
        return user;
    }

    private AppUser loadNonAdmin(Long userId) {
        AppUser user = get(userId);
        if (user.isAdmin()) {
            throw new ApiException(ErrorCode.ADMIN_PROTECTED);
        }
        return user;
    }

    private Instant tempPasswordExpiry() {
        return clock.instant().plus(TEMP_PASSWORD_TTL);
    }

    private static Specification<AppUser> toSpecification(UserFilter filter) {
        Specification<AppUser> spec = (root, query, cb) -> cb.conjunction();
        if (filter.q() != null && !filter.q().isBlank()) {
            String pattern = "%" + escapeLike(filter.q().strip().toLowerCase(Locale.ROOT)) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(root.get("email"), pattern, '\\'),
                    cb.like(cb.lower(root.get("fullName")), pattern, '\\')));
        }
        if (filter.role() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("role"), filter.role()));
        }
        if (filter.status() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), filter.status()));
        }
        return spec;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
