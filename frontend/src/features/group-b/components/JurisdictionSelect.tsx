import { Alert, Button, MenuItem, Stack } from '@mui/material';
import type { Jurisdiction } from '../types';
import { GroupBSelect } from './GroupBSelect';

export function JurisdictionSelect({
  value,
  jurisdictions,
  loading,
  failed,
  required = false,
  includeAll = false,
  size = 'small',
  width,
  onChange,
  onRetry,
}: {
  value: string;
  jurisdictions: Jurisdiction[];
  loading: boolean;
  failed: boolean;
  required?: boolean;
  includeAll?: boolean;
  size?: 'small' | 'medium';
  width?: number | string;
  onChange: (code: string) => void;
  onRetry: () => void;
}) {
  return (
    <Stack spacing={0.75} sx={{ width: width ?? '100%', minWidth: width ?? undefined, flex: width === undefined ? undefined : `0 0 ${typeof width === 'number' ? `${width}px` : width}`, overflow: 'visible' }}>
      <GroupBSelect
        label="Jurisdiction"
        value={value}
        onChange={onChange}
        size={size}
        width="100%"
        required={required}
        disabled={loading}
        error={failed}
        displayEmpty
        helperText={loading ? 'Loading active jurisdictions…' : !failed && jurisdictions.length === 0 ? 'No active jurisdictions are available.' : undefined}
        renderValue={(selected) => {
          const code = String(selected ?? '');
          const selectedJurisdiction = jurisdictions.find((jurisdiction) => jurisdiction.code === code);
          if (selectedJurisdiction) return `${selectedJurisdiction.name} (${selectedJurisdiction.code})`;
          return includeAll ? 'All jurisdictions' : 'Select a jurisdiction';
        }}
      >
        {includeAll
          ? <MenuItem value="">All jurisdictions</MenuItem>
          : <MenuItem value="" disabled>Select a jurisdiction</MenuItem>}
        {jurisdictions.map((jurisdiction) => (
          <MenuItem key={jurisdiction.id} value={jurisdiction.code}>
            {jurisdiction.name} ({jurisdiction.code})
          </MenuItem>
        ))}
      </GroupBSelect>
      {failed && <Alert severity="error" action={<Button color="inherit" size="small" onClick={onRetry}>Retry</Button>}>
        Jurisdictions could not be loaded.
      </Alert>}
    </Stack>
  );
}

