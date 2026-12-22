package com.stockflow.inventory.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.inventory.domain.TransferStatus;
import com.stockflow.inventory.dto.CreateTransferRequest;
import com.stockflow.inventory.dto.ReceiveTransferRequest;
import com.stockflow.inventory.dto.ReturnTransferRequest;
import com.stockflow.inventory.dto.TransferSummary;
import com.stockflow.inventory.dto.TransferView;
import com.stockflow.inventory.dto.UpdateTransferRequest;
import com.stockflow.inventory.dto.VersionRequest;
import com.stockflow.inventory.dto.WarehouseRef;
import com.stockflow.inventory.service.TransferReceivingService;
import com.stockflow.inventory.service.TransferService;
import com.stockflow.inventory.service.TransferService.TransferFilter;
import com.stockflow.inventory.service.TransferShippingService;
import com.stockflow.security.Caller;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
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
 * /api/stock-transfers (contracts/stock-transfers-api.md). Mọi vai trò đọc trong phạm vi hai đầu kho; ghi chỉ STAFF, chặn
 * ở SecurityConfig, @PreAuthorize là lớp thứ hai.
 */
@RestController
@RequestMapping("/api/stock-transfers")
public class StockTransferController {

    private final TransferService service;
    private final TransferShippingService shipping;
    private final TransferReceivingService receiving;

    public StockTransferController(TransferService service, TransferShippingService shipping,
            TransferReceivingService receiving) {
        this.service = service;
        this.shipping = shipping;
        this.receiving = receiving;
    }

    @GetMapping
    public PageResponse<TransferSummary> list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long fromWarehouseId,
            @RequestParam(required = false) Long toWarehouseId,
            @RequestParam(required = false) TransferStatus status,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) Boolean hasLoss,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        TransferFilter filter = new TransferFilter(q, fromWarehouseId, toWarehouseId, status, from, to, hasLoss);
        return PageResponse.of(service.list(Caller.from(jwt), filter, page, size), Function.identity());
    }

    /** Các kho cho bộ lọc danh sách, lấy từ chính những phiếu người gọi xem được. */
    @GetMapping("/warehouses")
    public List<WarehouseRef> filterWarehouses(@AuthenticationPrincipal Jwt jwt) {
        return service.filterWarehouses(Caller.from(jwt));
    }

    /** Các kho chọn làm kho đến được, gồm cả kho người gọi không được phân. */
    @GetMapping("/destinations")
    @PreAuthorize("hasRole('STAFF')")
    public List<WarehouseRef> destinations() {
        return service.destinations();
    }

    @GetMapping("/{id}")
    public TransferView get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return service.get(Caller.from(jwt), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('STAFF')")
    public TransferView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateTransferRequest request) {
        return service.create(Caller.from(jwt), request);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('STAFF')")
    public TransferView update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody UpdateTransferRequest request) {
        return service.update(Caller.from(jwt), id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('STAFF')")
    public TransferView cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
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

    @PostMapping("/{id}/ship")
    @PreAuthorize("hasRole('STAFF')")
    public TransferView ship(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody VersionRequest request) {
        return shipping.ship(Caller.from(jwt), id, request.version());
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasRole('STAFF')")
    public TransferView receive(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ReceiveTransferRequest request) {
        return receiving.receive(Caller.from(jwt), id, request);
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasRole('STAFF')")
    public TransferView sendBack(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ReturnTransferRequest request) {
        return receiving.sendBack(Caller.from(jwt), id, request.reason());
    }
}
