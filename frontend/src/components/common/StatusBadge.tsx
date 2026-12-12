import { Chip } from '@mui/material';
import { CancelOutlined, CheckCircleOutline, HelpOutline, HourglassEmptyOutlined } from '@mui/icons-material';
import type { ReactElement } from 'react';

type BadgeColor = 'default' | 'primary' | 'success' | 'warning' | 'error' | 'info';

const verificationStates: Record<string, { color: BadgeColor; icon: ReactElement }> = {
  UNVERIFIED: { color: 'warning', icon: <HelpOutline fontSize="small" /> },
  PENDING_REVIEW: { color: 'info', icon: <HourglassEmptyOutlined fontSize="small" /> },
  VERIFIED: { color: 'success', icon: <CheckCircleOutline fontSize="small" /> },
  REJECTED: { color: 'error', icon: <CancelOutlined fontSize="small" /> },
};

export function StatusBadge({ label, color = 'default' }: { label: string; color?: 'default' | 'primary' | 'success' | 'warning' | 'error' | 'info' }) {
  const verificationState = verificationStates[label.toUpperCase()];
  const badgeColor = color === 'default' ? verificationState?.color ?? color : color;

  return <Chip label={label} icon={verificationState?.icon} color={badgeColor} size="small" variant={badgeColor === 'default' ? 'outlined' : 'filled'} />;
}
