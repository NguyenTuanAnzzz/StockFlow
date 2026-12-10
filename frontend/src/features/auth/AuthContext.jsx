import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  api,
  PASSWORD_CHANGE_REQUIRED_EVENT,
  refreshSession,
  SESSION_EXPIRED_EVENT,
  setAccessToken,
} from '../../shared/api/client.js';
import { loginRequest } from './authApi.js';

// Trạng thái đăng nhập dùng chung cho cả ứng dụng (research R13).
// status: 'loading' khi đang khôi phục phiên lúc tải trang, sau đó 'authenticated' hoặc 'anonymous'.

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [status, setStatus] = useState('loading');
  const [user, setUser] = useState(null);

  const applyTokenResponse = useCallback((tokenResponse) => {
    setAccessToken(tokenResponse.accessToken);
    setUser(tokenResponse.user);
    setStatus('authenticated');
    return tokenResponse.user;
  }, []);

  const clearSession = useCallback(() => {
    setAccessToken(null);
    setUser(null);
    setStatus('anonymous');
  }, []);

  // Tải lại trang: access token mất khỏi bộ nhớ, dùng cookie refresh_token để lấy lại phiên.
  useEffect(() => {
    let cancelled = false;
    refreshSession()
      .then((data) => {
        if (!cancelled) applyTokenResponse(data);
      })
      .catch(() => {
        if (!cancelled) clearSession();
      });
    return () => {
      cancelled = true;
    };
  }, [applyTokenResponse, clearSession]);

  useEffect(() => {
    const markMustChange = () => setUser((current) => (current ? { ...current, mustChangePassword: true } : current));
    window.addEventListener(SESSION_EXPIRED_EVENT, clearSession);
    window.addEventListener(PASSWORD_CHANGE_REQUIRED_EVENT, markMustChange);
    return () => {
      window.removeEventListener(SESSION_EXPIRED_EVENT, clearSession);
      window.removeEventListener(PASSWORD_CHANGE_REQUIRED_EVENT, markMustChange);
    };
  }, [clearSession]);

  const login = useCallback(
    async (email, password) => {
      const data = await loginRequest(email, password);
      return applyTokenResponse(data);
    },
    [applyTokenResponse],
  );

  const logout = useCallback(async () => {
    try {
      await api('/api/auth/logout', { method: 'POST' });
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const logoutAll = useCallback(async () => {
    try {
      await api('/api/auth/logout-all', { method: 'POST' });
    } finally {
      clearSession();
    }
  }, [clearSession]);

  /** Sau khi đổi mật khẩu, server trả TokenResponse mới (pwd_change=false). */
  const updateSession = useCallback((tokenResponse) => applyTokenResponse(tokenResponse), [applyTokenResponse]);

  const value = useMemo(
    () => ({ status, user, login, logout, logoutAll, updateSession }),
    [status, user, login, logout, logoutAll, updateSession],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside <AuthProvider>');
  return context;
}
