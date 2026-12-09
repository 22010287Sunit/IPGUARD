import { InboxOutlined } from '@mui/icons-material';
import { Box, Stack, Typography } from '@mui/material';
import type { ReactNode } from 'react';

export function EmptyState({ title, description, action }: { title: string; description?: string; action?: ReactNode }) {
  return (
    <Stack alignItems="center" textAlign="center" spacing={1} sx={{ py: 6, px: 2 }}>
      <Box sx={{ width: 48, height: 48, borderRadius: 3, display: 'grid', placeItems: 'center', bgcolor: 'action.hover', color: 'text.secondary', mb: 1 }}>
        <InboxOutlined />
      </Box>
      <Typography variant="h6">{title}</Typography>
      {description && <Typography color="text.secondary" variant="body2" maxWidth={440}>{description}</Typography>}
      {action}
    </Stack>
  );
}
