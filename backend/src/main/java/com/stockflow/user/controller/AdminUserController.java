package com.stockflow.user.controller;

import com.stockflow.common.api.PageResponse;
import com.stockflow.security.CurrentUser;
import com.stockflow.user.domain.Role;
import com.stockflow.user.domain.UserStatus;
import com.stockflow.user.dto.ChangeRoleRequest;
import com.stockflow.user.dto.CreateUserRequest;
import com.stockflow.user.dto.ResetPasswordRequest;
import com.stockflow.user.dto.UserView;
import com.stockflow.user.service.UserAdminService;
import com.stockflow.user.service.UserAdminService.UserFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** /api/admin/users (contracts/auth-api.md "Quản trị"). Chỉ ADMIN; không có DELETE (FR-027). */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class AdminUserController {

    private final UserAdminService service;

    public AdminUserController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<UserView> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(service.list(new UserFilter(q, role, status), page, size), UserView::from);
    }

    @GetMapping("/{id}")
    public UserView get(@PathVariable Long id) {
        return UserView.from(service.get(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateUserRequest request,
            HttpServletRequest http) {
        return UserView.from(service.create(CurrentUser.id(jwt), request.email(), request.fullName(),
                request.role(), request.temporaryPassword(), http.getRemoteAddr()));
    }

    @PatchMapping("/{id}/role")
    public UserView changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ChangeRoleRequest request, HttpServletRequest http) {
        return UserView.from(service.changeRole(CurrentUser.id(jwt), id, request.role(), http.getRemoteAddr()));
    }

    @PostMapping("/{id}/reset-password")
    public UserView resetPassword(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
            @Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        return UserView.from(service.resetPassword(CurrentUser.id(jwt), id, request.temporaryPassword(),
                http.getRemoteAddr()));
    }

    @PostMapping("/{id}/lock")
    public UserView lock(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, HttpServletRequest http) {
        return UserView.from(service.lock(CurrentUser.id(jwt), id, http.getRemoteAddr()));
    }

    @PostMapping("/{id}/unlock")
    public UserView unlock(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id, HttpServletRequest http) {
        return UserView.from(service.unlock(CurrentUser.id(jwt), id, http.getRemoteAddr()));
    }
}
