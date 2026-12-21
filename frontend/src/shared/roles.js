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

/** Tên hiển thị của loại sự kiện bảo mật (FR-024). */
export const EVENT_LABELS = {
  LOGIN_SUCCESS: 'Đăng nhập thành công',
  LOGIN_FAILED: 'Đăng nhập sai',
  LOGIN_BLOCKED: 'Bị tạm chặn đăng nhập',
  LOGIN_REJECTED_LOCKED: 'Đăng nhập vào tài khoản đã khóa',
  PASSWORD_CHANGED: 'Đổi mật khẩu',
  PASSWORD_RESET: 'Admin đặt lại mật khẩu',
  USER_CREATED: 'Tạo tài khoản',
  ROLE_CHANGED: 'Đổi vai trò',
  USER_LOCKED: 'Khóa tài khoản',
  USER_UNLOCKED: 'Mở khóa tài khoản',
  LOGOUT_ALL: 'Đăng xuất khỏi mọi thiết bị',
  WAREHOUSE_ASSIGNED: 'Phân vào kho',
  WAREHOUSE_UNASSIGNED: 'Gỡ khỏi kho',
};
