package com.stockflow.audit.controller;

import com.stockflow.audit.domain.SecurityEventType;
import com.stockflow.audit.dto.SecurityEventView;
import com.stockflow.audit.service.SecurityEventQueryService;
import com.stockflow.audit.service.SecurityEventQueryService.EventFilter;
import com.stockflow.common.api.PageResponse;
import com.stockflow.common.error.ApiException;
import com.stockflow.common.error.ErrorCode;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/admin/security-events. Chỉ ADMIN (FR-035); không có endpoint sửa hay xóa (FR-030). */
@RestController
@RequestMapping("/api/admin/security-events")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSecurityEventController {

    private final SecurityEventQueryService service;

    public AdminSecurityEventController(SecurityEventQueryService service) {
        this.service = service;
    }

    /** from, to là thời điểm ISO-8601 (ví dụ 2026-12-10T00:00:00Z); lấy sự kiện trong [from, to). */
    @GetMapping
    public PageResponse<SecurityEventView> search(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) SecurityEventType type,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + SecurityEventQueryService.DEFAULT_PAGE_SIZE) int size) {
        if (from != null && to != null && !to.isAfter(from)) {
            throw ApiException.fieldError(ErrorCode.VALIDATION_FAILED, "to", "Thời điểm kết thúc phải sau thời điểm bắt đầu");
        }
        return service.search(new EventFilter(userId, type, from, to), page, size);
    }
}
