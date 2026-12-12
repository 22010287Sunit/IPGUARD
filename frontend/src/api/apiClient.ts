import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';

export const apiClient = axios.create({
  baseURL: '/api',
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
});

type SessionExpiredListener = () => void;
const sessionExpiredListeners = new Set<SessionExpiredListener>();
const passwordChangeListeners = new Set<SessionExpiredListener>();
let sessionExpiryPublished = false;

export function subscribeToSessionExpiry(listener: SessionExpiredListener): () => void {
  sessionExpiredListeners.add(listener);
  return () => {
    sessionExpiredListeners.delete(listener);
  };
}

export function subscribeToRequiredPasswordChange(listener: SessionExpiredListener): () => void {
  passwordChangeListeners.add(listener);
  return () => passwordChangeListeners.delete(listener);
}

export function markSessionAuthenticated(): void {
  sessionExpiryPublished = false;
}

function publishSessionExpiry(): void {
  if (sessionExpiryPublished) return;
  sessionExpiryPublished = true;
  sessionExpiredListeners.forEach((listener) => listener());
}

function requestPath(config: InternalAxiosRequestConfig): string {
  const url = config.url ?? '';
  if (/^https?:\/\//i.test(url)) return new URL(url).pathname;

  const base = (config.baseURL ?? '').replace(/\/+$/, '');
  const relativeUrl = url.replace(/^\/+/, '');
  return new URL(`${base}/${relativeUrl}`, window.location.origin).pathname;
}

function isExpectedAuthenticationFailure(error: AxiosError): boolean {
  const config = error.config;
  if (!config) return false;

  const method = (config.method ?? 'get').toLowerCase();
  const path = requestPath(config);
  return (method === 'get' && path === '/api/auth/me')
    || (method === 'post' && path === '/api/auth/login');
}

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const body = error.response?.data as { code?: string } | undefined;
    if (error.response?.status === 403 && body?.code === 'PASSWORD_CHANGE_REQUIRED') {
      passwordChangeListeners.forEach((listener) => listener());
    }
    if (error.response?.status === 401 && !isExpectedAuthenticationFailure(error)) {
      publishSessionExpiry();
    }
    return Promise.reject(error);
  },
);
