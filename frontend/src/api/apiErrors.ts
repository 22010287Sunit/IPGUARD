import axios from 'axios';

interface ApiErrorBody {
  error?: string;
  code?: string;
  detail?: string;
  title?: string;
}

const messages: Record<string, string> = {
  INVALID_EMAIL: 'Enter a valid email address.', INVALID_DISPLAY_NAME: 'Enter a display name.',
  INVALID_PASSWORD: 'The password does not meet the password requirements.', DUPLICATE_EMAIL: 'A user with this email already exists.',
  CANNOT_DISABLE_SELF: 'You cannot disable your own account.', CANNOT_RESET_SELF: 'You cannot reset your own password.',
  ACCOUNT_LOCKED: 'This account is locked. Use Unlock to restore access.', INVALID_ACCOUNT_STATUS: 'Choose Active or Disabled. Locked accounts must be unlocked.',
  LAST_GLOBAL_ADMIN: 'At least one active administrator must remain.', CANNOT_UNLOCK_SELF: 'You cannot unlock your own account.',
  ACCOUNT_NOT_LOCKED: 'This account is not locked.', CANNOT_REQUIRE_SELF: 'You cannot require a password change for your own account.',
  USER_NOT_ACTIVE: 'Only active users can be selected for this action.', USER_NOT_RESETTABLE: 'This account cannot have its password reset.',
  ROLE_NOT_ASSIGNABLE: 'That role and scope combination cannot be assigned.',
  DUPLICATE_ROLE_ASSIGNMENT: 'This user already has this role at the selected scope.',
  INVALID_ROLE_SCOPE: 'The selected role scope is invalid.',
  INVALID_PORTFOLIO: 'The portfolio is unavailable.', INVALID_ASSIGNMENT_EXPIRY: 'Choose a future expiry date.',
  DATA_CONFLICT: 'The change conflicts with existing data.', RESOURCE_NOT_FOUND: 'The requested user or assignment was not found.',
  FORBIDDEN: 'You do not have permission to perform this action.', UNAUTHORIZED: 'Please sign in again.',
  PASSWORD_CHANGE_REQUIRED: 'An administrator has required you to choose a new password.', INVALID_PAGE: 'The requested page is invalid.',
  TASK_CONTEXT_REQUIRED: 'A task must be linked to at least one matter, patent, or protection record.',
  PERSISTENCE_FAILURE: 'The request could not be completed. Try again.', INVALID_CREDENTIALS: 'Invalid email or password.',
  INVALID_REQUEST: 'Check the submitted information and try again.', PASSWORD_REUSE: 'Choose a password different from your current one.',
  PASSWORD_CHANGE_NOT_REQUIRED: 'No required password change is pending.',
};

export function getApiErrorCode(error: unknown): string | undefined {
  return axios.isAxiosError<ApiErrorBody>(error) ? error.response?.data?.code : undefined;
}

export function apiErrorMessageForCode(code: string | undefined): string {
  return code ? messages[code] ?? 'The request could not be completed. Please try again.' : 'The request could not be completed. Please try again.';
}

export function getApiErrorMessage(error: unknown): string {
  if (!axios.isAxiosError<ApiErrorBody>(error)) {
    return error instanceof Error ? error.message : 'Something went wrong. Please try again.';
  }

  const body = error.response?.data;
  if (body?.code) return apiErrorMessageForCode(body.code);
  if (body?.error) return body.error;
  return 'The request could not be completed. Please try again.';
}

export function isUnauthorized(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 401;
}
