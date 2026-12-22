export type AccountStatus = 'ACTIVE' | 'DISABLED' | 'LOCKED' | 'INVITED';
export type RoleScope = 'GLOBAL' | 'PORTFOLIO' | 'MATTER';

export interface RoleAssignmentOptions {
  grantableRolesByScope: Partial<Record<RoleScope, string[]>>;
}

export interface UserRoleAssignment {
  assignmentId: number;
  roleKey: string;
  scopeType: RoleScope;
  portfolioId: number | null;
  matterId: number | null;
  expiresAt: string | null;
}

export interface AdminUser {
  userId: number;
  email: string;
  displayName: string;
  accountStatus: AccountStatus;
  lastLoginAt: string | null;
  createdAt: string;
  failedLoginAttempts: number;
  lockedAt: string | null;
  mustChangePassword: boolean;
  roleAssignments: UserRoleAssignment[];
}

export interface AdminUserPage {
  content: AdminUser[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CreateUserRequest {
  email: string;
  displayName: string;
  password: string;
}

export interface SetUserStatusRequest {
  status: 'ACTIVE' | 'DISABLED';
}

export interface CreateRoleAssignmentRequest {
  roleKey: string;
  scopeType: RoleScope;
  portfolioId?: number;
  matterId?: number;
  expiresAt?: string;
}

export interface CreatedRoleAssignment extends UserRoleAssignment {
  targetUserId: number;
  targetUserEmail: string;
  grantedByUserId: number;
  grantedAt: string;
}
