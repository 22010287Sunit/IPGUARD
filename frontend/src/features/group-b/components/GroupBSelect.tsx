import { useId, type ReactNode } from 'react';
import { FormControl, FormHelperText, InputLabel, Select } from '@mui/material';
import type { SelectChangeEvent } from '@mui/material/Select';

export function GroupBSelect({
  label,
  value,
  onChange,
  children,
  renderValue,
  size = 'small',
  width,
  required = false,
  disabled = false,
  helperText,
  error = false,
  displayEmpty = false,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  children: ReactNode;
  renderValue?: (selected: unknown) => ReactNode;
  size?: 'small' | 'medium';
  width?: number | string;
  required?: boolean;
  disabled?: boolean;
  helperText?: ReactNode;
  error?: boolean;
  displayEmpty?: boolean;
}) {
  const id = useId();
  const labelId = `${id}-label`;

  return (
    <FormControl
      variant="outlined"
      size={size}
      fullWidth={width === undefined}
      required={required}
      error={error}
      sx={width === undefined ? undefined : { width, minWidth: width, flex: `0 0 ${typeof width === 'number' ? `${width}px` : width}`, minHeight: size === 'small' ? 40 : 56 }}
    >
      <InputLabel id={labelId} shrink={displayEmpty || value !== ''}>{label}</InputLabel>
      <Select
        labelId={labelId}
        id={`${id}-select`}
        label={label}
        value={value}
        required={required}
        disabled={disabled}
        displayEmpty={displayEmpty}
        renderValue={renderValue}
        onChange={(event: SelectChangeEvent<string>) => onChange(event.target.value)}
      >
        {children}
      </Select>
      {helperText && <FormHelperText>{helperText}</FormHelperText>}
    </FormControl>
  );
}
