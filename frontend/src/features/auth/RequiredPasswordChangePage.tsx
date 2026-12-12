import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { Alert, Box, Button, Card, CardContent, IconButton, InputAdornment, Stack, TextField, Typography } from '@mui/material';
import { ArrowForward, Security, Visibility, VisibilityOff } from '@mui/icons-material';
import { getApiErrorCode, getApiErrorMessage } from '../../api/apiErrors';
import { useAuth } from './AuthProvider';

export function RequiredPasswordChangePage() {
  const { completeRequiredPasswordChange, logout, refreshSession, user } = useAuth();
  const navigate = useNavigate();
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmation, setShowConfirmation] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    if (newPassword !== confirmPassword) {
      setError('The passwords do not match.');
      return;
    }

    setBusy(true);
    try {
      await completeRequiredPasswordChange(newPassword);
      setNewPassword('');
      setConfirmPassword('');
      navigate('/command-center', { replace: true });
    } catch (requestError) {
      if (getApiErrorCode(requestError) === 'PASSWORD_CHANGE_NOT_REQUIRED') {
        setNewPassword('');
        setConfirmPassword('');
        await refreshSession();
        navigate('/command-center', { replace: true });
      } else {
        setError(getApiErrorMessage(requestError));
      }
    } finally {
      setBusy(false);
    }
  }

  async function handleLogout() {
    setError('');
    setBusy(true);
    try {
      await logout();
      navigate('/login', { replace: true });
    } catch (logoutError) {
      setError(getApiErrorMessage(logoutError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Box sx={{ minHeight: '100vh', bgcolor: 'background.default', color: 'text.primary' }}>
      <Box component="header" sx={{ minHeight: 72, px: { xs: 2, sm: 4 }, display: 'flex', alignItems: 'center', justifyContent: 'space-between', bgcolor: 'background.paper', borderBottom: '1px solid', borderColor: 'divider' }}>
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <Box sx={{ width: 38, height: 38, display: 'grid', placeItems: 'center', bgcolor: 'primary.main', color: 'primary.contrastText', borderRadius: 2, fontWeight: 600 }}>IP</Box>
          <Typography fontWeight={600} letterSpacing="0.1em">IPGUARD</Typography>
        </Stack>
        <Button onClick={() => void handleLogout()} disabled={busy}>Log out</Button>
      </Box>
      <Box component="main" sx={{ minHeight: 'calc(100vh - 72px)', display: 'grid', placeItems: 'center', px: 2, py: 5 }}>
        <Card variant="outlined" sx={{ width: '100%', maxWidth: 500, borderRadius: 4 }}>
          <CardContent sx={{ p: { xs: 3, sm: 4 } }}>
            <Stack spacing={2.5}>
              <Box>
                <Box sx={{ width: 44, height: 44, display: 'grid', placeItems: 'center', borderRadius: 2, bgcolor: 'primary.light', color: 'primary.dark', mb: 2 }}><Security /></Box>
                <Typography variant="h4" component="h1" fontWeight={600}>Choose a new password</Typography>
                <Typography color="text.secondary" sx={{ mt: 1 }}>{user?.displayName ? `${user.displayName}, an administrator` : 'An administrator'} has required you to replace your password before continuing.</Typography>
              </Box>
              {error && <Alert severity="error" role="alert">{error}</Alert>}
              <Box component="form" onSubmit={(event) => void submit(event)} noValidate>
                <Stack spacing={2}>
                  <TextField
                    label="New password"
                    type={showPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(event) => setNewPassword(event.target.value)}
                    required
                    fullWidth
                    InputProps={{ endAdornment: <InputAdornment position="end"><IconButton aria-label={showPassword ? 'Hide new password' : 'Show new password'} onClick={() => setShowPassword((shown) => !shown)} edge="end">{showPassword ? <VisibilityOff /> : <Visibility />}</IconButton></InputAdornment> }}
                  />
                  <TextField
                    label="Confirm new password"
                    type={showConfirmation ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(event) => setConfirmPassword(event.target.value)}
                    required
                    fullWidth
                    InputProps={{ endAdornment: <InputAdornment position="end"><IconButton aria-label={showConfirmation ? 'Hide confirmation' : 'Show confirmation'} onClick={() => setShowConfirmation((shown) => !shown)} edge="end">{showConfirmation ? <VisibilityOff /> : <Visibility />}</IconButton></InputAdornment> }}
                  />
                  <Typography variant="caption" color="text.secondary">Use at least 10 characters and include at least one special character.</Typography>
                  <Button type="submit" variant="contained" size="large" endIcon={<ArrowForward />} disabled={busy || !newPassword || !confirmPassword}>Set new password</Button>
                </Stack>
              </Box>
            </Stack>
          </CardContent>
        </Card>
      </Box>
    </Box>
  );
}
