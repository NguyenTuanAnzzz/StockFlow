package com.stockflow.user.dto;

import com.stockflow.user.domain.AssignableRole;
import jakarta.validation.constraints.NotNull;

/** Body của PATCH /api/admin/users/{id}/role; data-model.md app_user.role, chỉ MANAGER/STAFF (FR-006). */
public record ChangeRoleRequest(@NotNull(message = "Vui lòng chọn vai trò") AssignableRole role) {
}
