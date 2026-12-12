import { useRef, useState } from 'react';
import { Alert, IconButton, InputAdornment, Stack, TextField, Typography } from '@mui/material';
import { Visibility, VisibilityOff } from '@mui/icons-material';
import { useMutation } from '@tanstack/react-query';
import { getApiErrorMessage } from '../../../api/apiErrors';
import { adminUsersApi } from '../api';
import { FormDialog } from '../../../components/common/FormDialog';

interface ResetPasswordDialogProps {
  open: boolean;
  userId: number | null;
  userName: string;
  onClose: () => void;
  onReset: () => void;
}

export function ResetPasswordDialog({ open, userId, userName, onClose, onReset }: ResetPasswordDialogProps) {
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const passwordRef = useRef('');
  passwordRef.current = password;

  const resetPassword = useMutation({
    mutationFn: () => {
      if (userId === null) throw new Error('Select a user to reset.');
      return adminUsersApi.resetPassword(userId, passwordRef.current);
    },
  });

  function clearForm() {
    setPassword('');
    passwordRef.current = '';
    setShowPassword(false);
    setError('');
  }

  function close() {
    if (resetPassword.isPending) return;
    clearForm();
    onClose();
  }

  async function submit() {
    setError('');
    try {
      await resetPassword.mutateAsync();
      clearForm();
      onReset();
      onClose();
    } catch (requestError) {
      setPassword('');
      passwordRef.current = '';
      setShowPassword(false);
      setError(getApiErrorMessage(requestError));
    }
  }

  return (
    <FormDialog open={open} title={`Reset password for ${userName}`} submitLabel="Set temporary password" onClose={close} onSubmit={() => void submit()} busy={resetPassword.isPending}>
      <Stack spacing={2}>
        {error && <Alert severity="error" role="alert">{error}</Alert>}
        <TextField
          label="Temporary password"
          type={showPassword ? 'text' : 'password'}
          autoComplete="new-password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
          fullWidth
          InputProps={{
            endAdornment: <InputAdornment position="end"><IconButton aria-label={showPassword ? 'Hide temporary password' : 'Show temporary password'} onClick={() => setShowPassword((shown) => !shown)} edge="end">{showPassword ? <VisibilityOff /> : <Visibility />}</IconButton></InputAdornment>,
          }}
          helperText="At least 10 characters and one special character."
        />
        <Typography variant="body2" color="text.secondary">Share this temporary password with the user directly, for example in person or by phone. It is not shown again. The user must set a new password at next login.</Typography>
      </Stack>
    </FormDialog>
  );
}
