import { Search } from '@mui/icons-material';
import { InputAdornment, TextField } from '@mui/material';

interface SearchFieldProps {
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  fullWidth?: boolean;
}

export function SearchField({ value, onChange, placeholder = 'Search', fullWidth = false }: SearchFieldProps) {
  return (
    <TextField
      value={value}
      onChange={(event) => onChange(event.target.value)}
      placeholder={placeholder}
      size="small"
      fullWidth={fullWidth}
      sx={{ bgcolor: 'background.paper' }}
      inputProps={{ 'aria-label': placeholder }}
      InputProps={{ startAdornment: <InputAdornment position="start"><Search fontSize="small" /></InputAdornment> }}
    />
  );
}
