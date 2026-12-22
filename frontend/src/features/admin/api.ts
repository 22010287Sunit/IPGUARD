import { apiClient } from '../../api/apiClient';
import type {
  AdminUserPage,
  CreateRoleAssignmentRequest,
  CreateUserRequest,
  CreatedRoleAssignment,
  RoleAssignmentOptions,
  SetUserStatusRequest,
} from './types';

export const adminUsersApi = {
  async roleAssignmentOptions(): Promise<RoleAssignmentOptions> {
    const response = await apiClient.get<RoleAssignmentOptions>('/admin/role-assignment-options');
    return response.data;
  },

  async list(page: number, size: number): Promise<AdminUserPage> {
    const response = await apiClient.get<AdminUserPage>('/admin/users', { params: { page, size } });
    return response.data;
  },

  async create(request: CreateUserRequest): Promise<void> {
    await apiClient.post('/admin/users', request);
  },

  async setStatus(userId: number, request: SetUserStatusRequest): Promise<void> {
    await apiClient.patch(`/admin/users/${userId}/status`, request);
  },

  async unlock(userId: number): Promise<void> {
    await apiClient.post(`/admin/users/${userId}/unlock`);
  },

  async requirePasswordChange(userId: number): Promise<void> {
    await apiClient.post(`/admin/users/${userId}/require-password-change`);
  },

  async resetPassword(userId: number, temporaryPassword: string): Promise<void> {
    await apiClient.post(`/admin/users/${userId}/reset-password`, { temporaryPassword });
  },

  async createRoleAssignment(userId: number, request: CreateRoleAssignmentRequest): Promise<CreatedRoleAssignment> {
    const response = await apiClient.post<CreatedRoleAssignment>(`/admin/users/${userId}/role-assignments`, request);
    return response.data;
  },

  async revokeRoleAssignment(assignmentId: number): Promise<void> {
    await apiClient.delete(`/admin/role-assignments/${assignmentId}`);
  },
};
