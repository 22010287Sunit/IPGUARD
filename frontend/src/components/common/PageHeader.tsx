import { Box, Chip, Stack, Typography } from '@mui/material';
import type { ReactNode } from 'react';

interface PageHeaderProps {
  title: string;
  description?: string;
  eyebrow?: string;
  action?: ReactNode;
  placeholder?: boolean;
}

export function PageHeader({ title, description, eyebrow, action, placeholder = false }: PageHeaderProps) {
  return (
    <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ xs: 'flex-start', sm: 'center' }} gap={2}>
      <Box>
        {eyebrow && <Typography variant="overline" color="text.secondary" fontWeight={600}>{eyebrow}</Typography>}
        <Stack direction="row" alignItems="center" gap={1.25} flexWrap="wrap">
          <Typography variant="h4" component="h1" color="text.primary">{title}</Typography>
          {placeholder && <Chip label="Phase 1 placeholder" size="small" variant="outlined" color="default" />}
        </Stack>
        {description && <Typography color="text.secondary" sx={{ mt: 0.75 }}>{description}</Typography>}
      </Box>
      {action}
    </Stack>
  );
}
