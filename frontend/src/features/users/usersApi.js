import { api } from '../../shared/api/client.js';

// Gọi API quản trị tài khoản (contracts/auth-api.md "Quản trị").

export function listUsers({ q = '', role = '', status = '', page = 0, size = 20 }, signal) {
  const params = new URLSearchParams();
  if (q.trim()) params.set('q', q.trim());
  if (role) params.set('role', role);
  if (status) params.set('status', status);
  params.set('page', String(page));
  params.set('size', String(size));
  return api(`/api/admin/users?${params}`, { signal });
}

export function getUser(id, signal) {
  return api(`/api/admin/users/${encodeURIComponent(id)}`, { signal });
}

export function createUser({ email, fullName, role, temporaryPassword }) {
  return api('/api/admin/users', { method: 'POST', body: { email, fullName, role, temporaryPassword } });
}

export function changeRole(id, role) {
  return api(`/api/admin/users/${encodeURIComponent(id)}/role`, { method: 'PATCH', body: { role } });
}

export function resetPassword(id, temporaryPassword) {
  return api(`/api/admin/users/${encodeURIComponent(id)}/reset-password`, {
    method: 'POST',
    body: { temporaryPassword },
  });
}

/** Chuyển lỗi của server thành { fieldErrors, message } để hiện đúng chỗ. */
export function describeUserError(error) {
  const fieldErrors = Object.fromEntries((error?.fieldErrors ?? []).map((f) => [f.field, f.message]));
  switch (error?.code) {
    case 'EMAIL_TAKEN':
      return { fieldErrors: { email: 'Email này đã được dùng, kể cả bởi tài khoản đã khóa.' }, message: '' };
    case 'PASSWORD_POLICY':
      return {
        fieldErrors: { temporaryPassword: 'Mật khẩu tạm phải từ 8 đến 64 ký tự, có cả chữ và số.' },
        message: '',
      };
    case 'ADMIN_PROTECTED':
      return { fieldErrors: {}, message: 'Không thể thao tác với tài khoản Admin.' };
    case 'USER_NOT_FOUND':
      return { fieldErrors: {}, message: 'Không tìm thấy người dùng này.' };
    case 'FORBIDDEN':
      return { fieldErrors: {}, message: 'Bạn không có quyền thực hiện thao tác này.' };
    case 'VALIDATION_FAILED':
      return { fieldErrors, message: Object.keys(fieldErrors).length ? '' : 'Dữ liệu chưa hợp lệ.' };
    default:
      return { fieldErrors: {}, message: 'Không kết nối được tới máy chủ. Vui lòng thử lại sau ít phút.' };
  }
}

/** Nhật ký bảo mật (FR-029). from/to là Date; lấy sự kiện trong [from, to). */
export function listSecurityEvents({ userId = '', type = '', from = null, to = null, page = 0, size = 50 }, signal) {
  const params = new URLSearchParams();
  if (userId) params.set('userId', String(userId));
  if (type) params.set('type', type);
  if (from) params.set('from', from.toISOString());
  if (to) params.set('to', to.toISOString());
  params.set('page', String(page));
  params.set('size', String(size));
  return api(`/api/admin/security-events?${params}`, { signal });
}

/** Các kho một người được phân (FR-012). */
export function getUserWarehouses(id, signal) {
  return api(`/api/admin/users/${encodeURIComponent(id)}/warehouses`, { signal });
}

export function lockUser(id) {
  return api(`/api/admin/users/${encodeURIComponent(id)}/lock`, { method: 'POST' });
}

export function unlockUser(id) {
  return api(`/api/admin/users/${encodeURIComponent(id)}/unlock`, { method: 'POST' });
}
