// Tên hiển thị của vai trò và trạng thái tài khoản, dùng chung mọi trang.
export const ROLE_LABELS = {
  ADMIN: 'Admin',
  MANAGER: 'Quản lý kho',
  STAFF: 'Nhân viên kho',
};

export const STATUS_LABELS = {
  ACTIVE: 'Đang hoạt động',
  LOCKED: 'Đã khóa',
};

/** Vai trò Admin được gán cho người khác (FR-003, FR-006). */
export const ASSIGNABLE_ROLES = ['MANAGER', 'STAFF'];
