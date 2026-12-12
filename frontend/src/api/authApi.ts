import { apiClient } from './apiClient';
import type { AuthUser, LoginCredentials } from '../types/auth';

export const authApi = {
  async currentUser(): Promise<AuthUser> {
    const response = await apiClient.get<AuthUser>('/auth/me');
    return response.data;
  },

  async login(credentials: LoginCredentials): Promise<AuthUser> {
    const response = await apiClient.post<AuthUser>('/auth/login', credentials);
    return response.data;
  },

  async logout(): Promise<void> {
    await apiClient.post<void>('/auth/logout');
  },

  async completeRequiredPasswordChange(newPassword: string): Promise<AuthUser> {
    const response = await apiClient.post<AuthUser>('/auth/complete-required-password-change', { newPassword });
    return response.data;
  },
};
