import axios from 'axios';
import { Alert } from '@mui/material';
import { ErrorState, RetryButton } from './ErrorState';

export const UNAVAILABLE_MESSAGE = 'Not available or you do not have access';

export function isUnavailableOrForbidden(error: unknown): boolean {
  return axios.isAxiosError(error) && (error.response?.status === 403 || error.response?.status === 404);
}

export function ApiRequestError({ error, retry, message = 'The request could not be completed.' }: {
  error: unknown; retry: () => void; message?: string;
}) {
  if (isUnavailableOrForbidden(error)) return <Alert severity="info" role="status">{UNAVAILABLE_MESSAGE}</Alert>;
  return <ErrorState message={message} action={<RetryButton onRetry={retry} />} />;
}
