// Lớp gọi API dùng chung (research R13, R15).
// - Access token chỉ giữ trong bộ nhớ, không lưu localStorage.
// - Mọi POST /api/auth/* gắn header X-CSRF-Token; mã lấy từ GET /api/auth/csrf.
// - Gặp 401 thì gọi refresh MỘT lần dùng chung cho mọi request đang chờ, rồi gửi lại.
// - Refresh thất bại thì phát sự kiện SESSION_EXPIRED_EVENT để màn hình về trang đăng nhập.

const BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '';
const AUTH_PREFIX = '/api/auth/';

export const SESSION_EXPIRED_EVENT = 'stockflow:session-expired';
export const PASSWORD_CHANGE_REQUIRED_EVENT = 'stockflow:password-change-required';

// Các endpoint này xác thực bằng cookie; không gửi Bearer để token hết hạn không làm hỏng refresh.
const COOKIE_AUTH_PATHS = new Set(['/api/auth/login', '/api/auth/refresh', '/api/auth/logout']);

let accessToken = null;
let csrfToken = null;
let csrfPromise = null;
let refreshPromise = null;

export class ApiError extends Error {
  constructor(status, body) {
    super(body?.message ?? `Request failed with status ${status}`);
    this.name = 'ApiError';
    this.status = status;
    this.code = body?.code ?? null;
    this.fieldErrors = body?.fieldErrors ?? [];
    this.retryAfterSeconds = body?.retryAfterSeconds ?? null;
  }
}

export function setAccessToken(token) {
  accessToken = token;
}

export function getAccessToken() {
  return accessToken;
}

async function readBody(response) {
  if (response.status === 204) return null;
  const text = await response.text();
  if (!text) return null;
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function ensureCsrf(force = false) {
  if (csrfToken && !force) return Promise.resolve(csrfToken);
  if (!csrfPromise) {
    csrfPromise = fetch(`${BASE_URL}/api/auth/csrf`, { credentials: 'include' })
      .then(async (response) => {
        const body = await readBody(response);
        if (!response.ok) throw new ApiError(response.status, body);
        csrfToken = body.csrfToken;
        return csrfToken;
      })
      .finally(() => {
        csrfPromise = null;
      });
  }
  return csrfPromise;
}

async function send(path, { method = 'GET', body, headers = {}, signal } = {}) {
  const isAuthPost = method !== 'GET' && path.startsWith(AUTH_PREFIX);
  const finalHeaders = { Accept: 'application/json', ...headers };

  if (body !== undefined) finalHeaders['Content-Type'] = 'application/json';
  if (accessToken && !COOKIE_AUTH_PATHS.has(path)) finalHeaders.Authorization = `Bearer ${accessToken}`;
  if (isAuthPost) finalHeaders['X-CSRF-Token'] = await ensureCsrf();

  const response = await fetch(`${BASE_URL}${path}`, {
    method,
    headers: finalHeaders,
    body: body === undefined ? undefined : JSON.stringify(body),
    credentials: 'include',
    signal,
  });
  return { response, data: await readBody(response) };
}

/** Làm mới access token bằng cookie refresh_token. Nhiều lời gọi cùng lúc dùng chung một request. */
export function refreshSession() {
  if (!refreshPromise) {
    refreshPromise = (async () => {
      let { response, data } = await send('/api/auth/refresh', { method: 'POST' });
      if (response.status === 403 && data?.code === 'CSRF_INVALID') {
        await ensureCsrf(true);
        ({ response, data } = await send('/api/auth/refresh', { method: 'POST' }));
      }
      if (!response.ok) {
        accessToken = null;
        throw new ApiError(response.status, data);
      }
      accessToken = data.accessToken;
      return data;
    })().finally(() => {
      refreshPromise = null;
    });
  }
  return refreshPromise;
}

function notifySessionExpired() {
  accessToken = null;
  window.dispatchEvent(new CustomEvent(SESSION_EXPIRED_EVENT));
}

/**
 * Gọi API. Trả về body JSON (hoặc null với 204), ném ApiError khi lỗi.
 * @param {string} path đường dẫn bắt đầu bằng /api
 * @param {{ method?: string, body?: unknown, headers?: object, signal?: AbortSignal }} [options]
 */
export async function api(path, options = {}) {
  let { response, data } = await send(path, options);

  // Mã CSRF có thể đã cũ (ví dụ cookie hết hạn): lấy mã mới và thử lại một lần.
  if (response.status === 403 && data?.code === 'CSRF_INVALID') {
    await ensureCsrf(true);
    ({ response, data } = await send(path, options));
  }

  // Access token hết hạn: refresh một lần rồi gửi lại. Không áp dụng cho chính các endpoint /api/auth/*.
  if (response.status === 401 && !path.startsWith(AUTH_PREFIX)) {
    try {
      await refreshSession();
    } catch {
      notifySessionExpired();
      throw new ApiError(response.status, data);
    }
    ({ response, data } = await send(path, options));
    if (response.status === 401) {
      notifySessionExpired();
    }
  }

  // Server bắt đổi mật khẩu trước (FR-011): báo để giao diện chuyển sang trang đổi mật khẩu.
  if (response.status === 403 && data?.code === 'PASSWORD_CHANGE_REQUIRED') {
    window.dispatchEvent(new CustomEvent(PASSWORD_CHANGE_REQUIRED_EVENT));
  }

  if (!response.ok) throw new ApiError(response.status, data);
  return data;
}
