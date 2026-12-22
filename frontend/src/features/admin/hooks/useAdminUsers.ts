import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminUsersApi } from '../api';
import type { CreateRoleAssignmentRequest, SetUserStatusRequest } from '../types';

const adminUsersKey = ['admin-users'] as const;

export function useAdminUsers(page: number, size: number) {
  return useQuery({
    queryKey: [...adminUsersKey, page, size],
    queryFn: () => adminUsersApi.list(page, size),
  });
}

export function useRoleAssignmentOptions(enabled: boolean) {
  return useQuery({
    queryKey: ['admin-role-assignment-options'],
    queryFn: () => adminUsersApi.roleAssignmentOptions(),
    enabled,
    staleTime: 60_000,
  });
}

export function useAdminUserMutations() {
  const queryClient = useQueryClient();
  const invalidateUsers = () => queryClient.invalidateQueries({ queryKey: adminUsersKey });

  return {
    setStatus: useMutation({
      mutationFn: ({ userId, status }: { userId: number; status: SetUserStatusRequest['status'] }) => adminUsersApi.setStatus(userId, { status }),
      onSuccess: invalidateUsers,
    }),
    unlock: useMutation({ mutationFn: (userId: number) => adminUsersApi.unlock(userId), onSuccess: invalidateUsers }),
    requirePasswordChange: useMutation({ mutationFn: (userId: number) => adminUsersApi.requirePasswordChange(userId), onSuccess: invalidateUsers }),
    createRoleAssignment: useMutation({
      mutationFn: ({ userId, request }: { userId: number; request: CreateRoleAssignmentRequest }) => adminUsersApi.createRoleAssignment(userId, request),
      onSuccess: invalidateUsers,
    }),
    revokeRoleAssignment: useMutation({ mutationFn: (assignmentId: number) => adminUsersApi.revokeRoleAssignment(assignmentId), onSuccess: invalidateUsers }),
  };
}
