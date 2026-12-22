export interface AuthUser {
  userId: number;
  displayName: string;
  roles: string[];
  permissions: string[];
  mustChangePassword: boolean;
}

export interface LoginCredentials {
  email: string;
  password: string;
}
