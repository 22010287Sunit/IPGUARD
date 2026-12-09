import { Button, Dialog, DialogActions, DialogContent, DialogTitle } from '@mui/material';
import type { ReactNode } from 'react';

interface FormDialogProps {
  open: boolean;
  title: string;
  children: ReactNode;
  submitLabel?: string;
  onClose: () => void;
  onSubmit: () => void;
  busy?: boolean;
}

export function FormDialog({ open, title, children, submitLabel = 'Save', onClose, onSubmit, busy = false }: FormDialogProps) {
  return (
    <Dialog open={open} onClose={busy ? undefined : onClose} maxWidth="sm" fullWidth sx={{ '& .MuiDialogTitle-root': { color: 'text.primary' } }}>
      <DialogTitle>{title}</DialogTitle>
      <DialogContent sx={{ pt: '12px !important' }}>{children}</DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5 }}>
        <Button onClick={onClose} disabled={busy}>Cancel</Button>
        <Button onClick={onSubmit} variant="contained" disabled={busy}>{submitLabel}</Button>
      </DialogActions>
    </Dialog>
  );
}
