package com.stockflow.inventory.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.inventory.domain.DocumentKind;
import com.stockflow.inventory.domain.DocumentReason;
import com.stockflow.inventory.domain.DocumentStatus;
import com.stockflow.inventory.dto.CreateCompensationRequest;
import com.stockflow.inventory.dto.CreateDocumentRequest;
import com.stockflow.inventory.dto.DocumentSummary;
import com.stockflow.inventory.dto.DocumentView;
import com.stockflow.inventory.dto.UpdateDocumentRequest;
import com.stockflow.inventory.dto.VersionRequest;
import com.stockflow.inventory.service.CompensationService;
import com.stockflow.inventory.service.DocumentConfirmationService;
import com.stockflow.inventory.service.StockDocumentService;
import com.stockflow.inventory.service.StockDocumentService.DocumentFilter;
import com.stockflow.security.Caller;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * /api/stock-documents (contracts/stock-documents-api.md "Phiếu nhập, phiếu xuất"). Mọi vai trò đọc trong phạm vi kho
 * của mình; ghi chỉ STAFF, chặn ở SecurityConfig, @PreAuthorize là lớp thứ hai.
 */
@RestController
@RequestMapping("/api/stock-documents")
public class StockDocumentController {

    private final StockDocumentService service;
    private final DocumentConfirmationService confirmation;
    private final CompensationService compensation;

    public StockDocumentController(StockDocumentService service, DocumentConfirmationService confirmation,
            CompensationService compensation) {
        this.service = service;
        this.confirmation = confirmation;
        this.compensation = compensation;
    }

    @GetMapping
    public PageResponse<DocumentSummary> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) DocumentKind kind,
            @RequestParam(required = false) DocumentReason reason,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) DocumentStatus status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        DocumentFilter filter = new DocumentFilter(q, kind, reason, warehouseId, status, from, to);
        return PageResponse.of(service.list(Caller.from(jwt), filter, page, size), Function.identity());
    }

    @GetMapping("/{id}")
    public DocumentView get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.get(Caller.from(jwt), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('STAFF')")
    public DocumentView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateDocumentRequest request) {
        return service.create(Caller.from(jwt), request);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public DocumentView update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateDocumentRequest request) {
        return service.update(Caller.from(jwt), id, request);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('STAFF')")
    public DocumentView confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody VersionRequest request) {
        return confirmation.confirm(Caller.from(jwt), id, request.version());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STAFF')")
    public DocumentView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody VersionRequest request) {
        return service.cancel(Caller.from(jwt), id, request.version());
    }

    /** version nằm trên URL vì nhiều proxy bỏ body của DELETE. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('STAFF')")
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, @RequestParam Long version) {
        service.delete(Caller.from(jwt), id, version);
    }

    /** Lập phiếu bù cho phiếu {id}; trả về phiếu bù ở trạng thái nháp. */
    @PostMapping("/{id}/compensations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('STAFF')")
    public DocumentView compensate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody CreateCompensationRequest request) {
        return compensation.create(Caller.from(jwt), id, request);
    }
}
