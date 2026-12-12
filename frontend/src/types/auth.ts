export interface AuthUser {
  userId: number;
  displayName: string;
  roles: string[];
  mustChangePassword: boolean;
}

export interface LoginCredentials {
  email: string;
  password: string;
}
