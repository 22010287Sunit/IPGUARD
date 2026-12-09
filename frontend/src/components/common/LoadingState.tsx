import { Box, CircularProgress, Stack, Typography } from '@mui/material';

export function LoadingState({ label = 'Loading…', fullPage = false }: { label?: string; fullPage?: boolean }) {
  return (
    <Box sx={{ minHeight: fullPage ? '100vh' : 180, display: 'grid', placeItems: 'center' }}>
      <Stack alignItems="center" spacing={1.5}>
        <CircularProgress size={28} sx={{ color: 'primary.dark' }} />
        <Typography color="text.secondary" variant="body2">{label}</Typography>
      </Stack>
    </Box>
  );
}
