import { Box, Paper, Stack, Typography } from '@mui/material';
import { ConstructionOutlined } from '@mui/icons-material';
import { PageHeader } from '../components/common/PageHeader';
import { DisclaimerBanner } from '../components/common/DisclaimerBanner';

interface PlaceholderPageProps {
  title: string;
  description: string;
  showDisclaimer?: boolean;
}

export function PlaceholderPage({ title, description, showDisclaimer = false }: PlaceholderPageProps) {
  return (
    <Stack spacing={3}>
      <PageHeader title={title} description={description} eyebrow="IPGUARD WORKSPACE" placeholder />
      {showDisclaimer && <DisclaimerBanner />}
      <Paper variant="outlined" sx={{ borderRadius: 4, minHeight: 290, display: 'grid', placeItems: 'center', p: { xs: 3, md: 5 } }}>
        <Stack alignItems="center" spacing={1.5} textAlign="center" maxWidth={520}>
          <Box sx={{ width: 58, height: 58, display: 'grid', placeItems: 'center', borderRadius: 3, bgcolor: 'primary.light', color: 'primary.dark' }}><ConstructionOutlined /></Box>
          <Typography variant="h5" fontWeight={600}>This workspace is taking shape</Typography>
          <Typography color="text.secondary">The Phase 1 shell is ready. {title} data and workflows will be added in a later phase.</Typography>
        </Stack>
      </Paper>
    </Stack>
  );
}
