import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import axios from 'axios';
import { authApi } from '../../api/authApi';
import { isUnauthorized } from '../../api/apiErrors';
import { markSessionAuthenticated, subscribeToSessionExpiry } from '../../api/apiClient';
import type { AuthUser, LoginCredentials } from '../../types/auth';

type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated' | 'error';

interface AuthContextValue {
  user: AuthUser | null;
  status: AuthStatus;
  refreshSession: () => Promise<void>;
  login: (credentials: LoginCredentials) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [status, setStatus] = useState<AuthStatus>('loading');
  const initialSessionCheckStarted = useRef(false);

  const refreshSession = useCallback(async () => {
    setStatus('loading');
    try {
      const currentUser = await authApi.currentUser();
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

  const login = useCallback(async (credentials: LoginCredentials) => {
    await authApi.login(credentials);
    markSessionAuthenticated();
    const currentUser = await authApi.currentUser();
    markSessionAuthenticated();
    setUser(currentUser);
    setStatus('authenticated');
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

  const value = useMemo(() => ({ user, status, refreshSession, login, logout }), [user, status, refreshSession, login, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used inside AuthProvider.');
  return context;
}

export function getLoginErrorMessage(error: unknown): string {
  if (axios.isAxiosError<{ error?: string }>(error)) {
    return error.response?.data?.error ?? 'Sign in could not be completed. Please try again.';
  }
  return error instanceof Error ? error.message : 'Sign in could not be completed. Please try again.';
}
