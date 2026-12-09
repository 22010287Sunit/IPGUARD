export interface AuthUser {
  userId: number;
  displayName: string;
  roles: string[];
}

export interface LoginCredentials {
  email: string;
  password: string;
}
