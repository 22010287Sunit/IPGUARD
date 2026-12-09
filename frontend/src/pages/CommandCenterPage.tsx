import { Box, Paper, Stack, Typography } from '@mui/material';
import { ArrowForward, ShieldOutlined } from '@mui/icons-material';
import { PageHeader } from '../components/common/PageHeader';
import { EmptyState } from '../components/common/EmptyState';
import { StatusBadge } from '../components/common/StatusBadge';

export function CommandCenterPage() {
  return (
    <Stack spacing={3}>
      <PageHeader title="Command Center" description="A focused starting point for your IP protection work." eyebrow="OVERVIEW" placeholder />
      <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 4 }, borderRadius: 4, borderLeft: 4, borderLeftColor: 'primary.main', color: 'text.primary' }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} alignItems={{ xs: 'flex-start', sm: 'center' }} justifyContent="space-between" gap={3}>
          <Box>
            <StatusBadge label="FOUNDATION PHASE" color="info" />
            <Typography variant="h4" fontWeight={600} sx={{ mt: 2, maxWidth: 650 }}>Your protection workspace starts here.</Typography>
            <Typography color="text.secondary" sx={{ mt: 1, maxWidth: 660 }}>The navigation and secure sign-in foundation are ready. Module workspaces will be connected in later phases.</Typography>
          </Box>
          <Box sx={{ width: 82, height: 82, display: { xs: 'none', sm: 'grid' }, placeItems: 'center', bgcolor: 'primary.light', color: 'primary.dark', borderRadius: 4 }}><ShieldOutlined sx={{ fontSize: 42 }} /></Box>
        </Stack>
      </Paper>
      <Paper variant="outlined" sx={{ borderRadius: 4 }}>
        <EmptyState title="No activity to show yet" description="Activity and portfolio summaries will appear here when the Command Center workflow is implemented." action={<Stack direction="row" spacing={0.75} alignItems="center" color="text.secondary" sx={{ mt: 1 }}><Typography variant="caption">Workspace overview</Typography><ArrowForward fontSize="inherit" /></Stack>} />
      </Paper>
    </Stack>
  );
}
