import { Alert, Box, Button, Stack, Typography } from '@mui/material';
import type { ReactNode } from 'react';

interface ErrorStateProps {
  title?: string;
  message: string;
  action?: ReactNode;
}

export function ErrorState({ title = 'Unable to load this page', message, action }: ErrorStateProps) {
  return (
    <Alert severity="error" sx={{ alignItems: 'flex-start', p: 2.5, color: 'error.dark', bgcolor: 'error.light', borderColor: 'error.main' }}>
      <Stack spacing={1}>
        <Typography fontWeight={600}>{title}</Typography>
        <Typography variant="body2">{message}</Typography>
        {action && <Box>{action}</Box>}
      </Stack>
    </Alert>
  );
}

export function AccessDeniedState() {
  return <ErrorState title="Access denied" message="You do not have permission to view this page or perform this action." />;
}

export function RetryButton({ onRetry }: { onRetry: () => void }) {
  return <Button size="small" variant="outlined" onClick={onRetry}>Try again</Button>;
}
