import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import axios from 'axios';
import { authApi } from '../../api/authApi';
import { isUnauthorized } from '../../api/apiErrors';
import { markSessionAuthenticated, subscribeToRequiredPasswordChange, subscribeToSessionExpiry } from '../../api/apiClient';
import type { AuthUser, LoginCredentials } from '../../types/auth';

type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated' | 'error';

interface AuthContextValue {
  user: AuthUser | null;
  status: AuthStatus;
  refreshSession: () => Promise<void>;
  login: (credentials: LoginCredentials) => Promise<AuthUser>;
  completeRequiredPasswordChange: (newPassword: string) => Promise<AuthUser>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

function withSafePermissions(user: Omit<AuthUser, 'permissions'> & { permissions?: unknown }): AuthUser {
  return {
    ...user,
    permissions: Array.isArray(user.permissions)
      ? user.permissions.filter((permission): permission is string => typeof permission === 'string')
      : [],
  };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [status, setStatus] = useState<AuthStatus>('loading');
  const initialSessionCheckStarted = useRef(false);

  const refreshSession = useCallback(async () => {
    setStatus('loading');
    try {
      const currentUser = withSafePermissions(await authApi.currentUser());
      markSessionAuthenticated();
      setUser(currentUser);
      setStatus('authenticated');
    } catch (error) {
      if (isUnauthorized(error)) {
        setUser(null);
        setStatus('unauthenticated');
        return;
      }
      setStatus('error');
    }
  }, []);

  useEffect(() => {
    if (initialSessionCheckStarted.current) return;
    initialSessionCheckStarted.current = true;
    void refreshSession();
  }, [refreshSession]);

  useEffect(() => subscribeToSessionExpiry(() => {
    setUser(null);
    setStatus('unauthenticated');
  }), []);

  useEffect(() => subscribeToRequiredPasswordChange(() => {
    void refreshSession();
  }), [refreshSession]);

  const login = useCallback(async (credentials: LoginCredentials) => {
    await authApi.login(credentials);
    markSessionAuthenticated();
    const currentUser = withSafePermissions(await authApi.currentUser());
    markSessionAuthenticated();
    setUser(currentUser);
    setStatus('authenticated');
    return currentUser;
  }, []);

  const completeRequiredPasswordChange = useCallback(async (newPassword: string) => {
    const updatedUser = withSafePermissions(await authApi.completeRequiredPasswordChange(newPassword));
    markSessionAuthenticated();
    setUser(updatedUser);
    setStatus('authenticated');
    return updatedUser;
  }, []);

  const logout = useCallback(async () => {
    try {
      // Re-read /me so the CSRF cookie is present and the session is still valid.
      await authApi.currentUser();
    } catch (error) {
      if (isUnauthorized(error)) {
        setUser(null);
        setStatus('unauthenticated');
        return;
      }
      throw error;
    }

    try {
      await authApi.logout();
      setUser(null);
      setStatus('unauthenticated');
    } catch (error) {
      if (isUnauthorized(error)) {
        setUser(null);
        setStatus('unauthenticated');
        return;
      }
      throw error;
    }
  }, []);

  const value = useMemo(() => ({ user, status, refreshSession, login, completeRequiredPasswordChange, logout }), [user, status, refreshSession, login, completeRequiredPasswordChange, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider.');
  return context;
}

export function getLoginErrorMessage(error: unknown): string {
  if (axios.isAxiosError<{ error?: string }>(error)) {
    const code = (error.response?.data as { code?: string } | undefined)?.code;
    if (code === 'ACCOUNT_LOCKED') return 'This account is locked. Contact your administrator.';
    if (code === 'INVALID_CREDENTIALS') {
      const remaining = (error.response?.data as { attemptsRemaining?: unknown } | undefined)?.attemptsRemaining;
      return typeof remaining === 'number'
        ? `Invalid email or password. ${remaining} attempts remaining.`
        : 'Invalid email or password.';
    }
    return 'Sign in could not be completed. Please try again.';
  }
  return error instanceof Error ? error.message : 'Sign in could not be completed. Please try again.';
}
