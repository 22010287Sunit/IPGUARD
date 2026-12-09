import axios from 'axios';

interface ApiErrorBody {
  error?: string;
  detail?: string;
  title?: string;
}

export function getApiErrorMessage(error: unknown): string {
  if (!axios.isAxiosError<ApiErrorBody>(error)) {
    return error instanceof Error ? error.message : 'Something went wrong. Please try again.';
  }

  if (error.response?.status === 403) {
    return 'You do not have permission to perform this action.';
  }

  const body = error.response?.data;
  return body?.error ?? body?.detail ?? body?.title ?? error.message ?? 'The request could not be completed.';
}

export function isUnauthorized(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 401;
}
