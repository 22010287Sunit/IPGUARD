import { Alert } from '@mui/material';

export const LEGAL_DISCLAIMER = 'Planning information only — not legal advice or launch clearance. Patent expiry, regulatory exclusivity, and product associations do not establish a right to launch. Obtain qualified legal review.';

export function DisclaimerBanner() {
  return <Alert severity="info" variant="outlined" sx={{ borderRadius: 3, color: 'info.dark', bgcolor: 'info.light', borderColor: 'info.main' }}>{LEGAL_DISCLAIMER}</Alert>;
}
