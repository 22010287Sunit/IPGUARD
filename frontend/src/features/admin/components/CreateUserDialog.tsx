import { useRef, useState } from 'react';
import { Alert, IconButton, InputAdornment, Stack, TextField, Typography } from '@mui/material';
import { Visibility, VisibilityOff } from '@mui/icons-material';
import { useMutation } from '@tanstack/react-query';
import { getApiErrorMessage } from '../../../api/apiErrors';
import { adminUsersApi } from '../api';
import { FormDialog } from '../../../components/common/FormDialog';

interface CreateUserDialogProps {
  open: boolean;
  onClose: () => void;
  onCreated: () => void;
}

export function CreateUserDialog({ open, onClose, onCreated }: CreateUserDialogProps) {
  const [email, setEmail] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const passwordRef = useRef('');
  passwordRef.current = password;

  const createUser = useMutation({
    mutationFn: () => adminUsersApi.create({ email: email.trim(), displayName: displayName.trim(), password: passwordRef.current }),
  });

  function clearForm() {
    setEmail('');
    setDisplayName('');
    setPassword('');
    passwordRef.current = '';
    setShowPassword(false);
    setError('');
  }

  function close() {
    if (createUser.isPending) return;
    clearForm();
    onClose();
  }

  async function submit() {
    setError('');
    try {
      await createUser.mutateAsync();
      clearForm();
      onCreated();
      onClose();
    } catch (requestError) {
      setPassword('');
      passwordRef.current = '';
      setShowPassword(false);
      setError(getApiErrorMessage(requestError));
    }
  }

  return (
    <FormDialog open={open} title="Create user" submitLabel="Create user" onClose={close} onSubmit={() => void submit()} busy={createUser.isPending}>
      <Stack spacing={2}>
        {error && <Alert severity="error" role="alert">{error}</Alert>}
        <TextField label="Email address" type="email" autoComplete="off" value={email} onChange={(event) => setEmail(event.target.value)} required fullWidth />
        <TextField label="Display name" autoComplete="off" value={displayName} onChange={(event) => setDisplayName(event.target.value)} required fullWidth />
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
        <Typography variant="body2" color="text.secondary">Share this temporary password with the user directly, for example in person or by phone. It is not shown again. The user must set a new password at first login.</Typography>
      </Stack>
    </FormDialog>
  );
}
