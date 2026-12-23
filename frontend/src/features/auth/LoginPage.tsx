import { useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { Alert, Box, Button, Card, CardContent, Dialog, DialogContent, DialogTitle, IconButton, Stack, TextField, Tooltip, Typography } from '@mui/material';
import { ArrowForward, Close, InfoOutlined, Security } from '@mui/icons-material';
import { getLoginErrorMessage, useAuth } from './AuthProvider';

interface LoginLocationState {
  from?: { pathname?: string };
}

export function LoginPage() {
  const { login } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [aboutOpen, setAboutOpen] = useState(false);
  const returnTo = (location.state as LoginLocationState | null)?.from?.pathname ?? '/command-center';

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError('');
    setBusy(true);
    try {
      const user = await login({ email, password });
      navigate(user.mustChangePassword ? '/change-password-required' : returnTo, { replace: true });
    } catch (loginError) {
      setError(getLoginErrorMessage(loginError));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1.05fr 0.95fr' }, bgcolor: 'background.default' }}>
      <Box sx={{ display: { xs: 'none', md: 'flex' }, flexDirection: 'column', justifyContent: 'space-between', p: { md: 6, lg: 9 }, bgcolor: 'background.paper', color: 'text.primary' }}>
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <Box sx={{ width: 42, height: 42, display: 'grid', placeItems: 'center', bgcolor: 'primary.main', color: 'primary.contrastText', borderRadius: 2, fontWeight: 600 }}>IP</Box>
          <Typography variant="h6" letterSpacing="0.1em" fontWeight={600}>IPGUARD</Typography>
        </Stack>
        <Box maxWidth={500}>
          <Typography variant="overline" color="primary.dark" sx={{ letterSpacing: '0.16em' }}>INTELLECTUAL PROPERTY WORKSPACE</Typography>
          <Typography variant="h2" color="text.primary" fontWeight={600} lineHeight={1.12} sx={{ mt: 2, mb: 2.5 }}>A clearer view of your protection landscape.</Typography>
          <Typography variant="h6" color="text.secondary" fontWeight={400} sx={{ lineHeight: 1.65 }}>Organize records, preserve provenance, and keep important decisions grounded in verified information.</Typography>
        </Box>
        <Typography variant="caption" color="text.secondary">Planning information only. Legal decisions require qualified review.</Typography>
      </Box>
      <Box sx={{ display: 'grid', placeItems: 'center', px: 2.5, py: 6 }}>
        <Card variant="outlined" sx={{ width: '100%', maxWidth: 440, borderRadius: 4, boxShadow: 1 }}>
          <CardContent sx={{ p: { xs: 3, sm: 4.5 } }}>
            <Stack spacing={3}>
              <Box>
                <Box sx={{ width: 44, height: 44, display: 'grid', placeItems: 'center', borderRadius: 2, bgcolor: 'primary.light', color: 'primary.dark', mb: 2 }}><Security /></Box>
                <Typography variant="h4" component="h1" fontWeight={600}>Welcome back</Typography>
                <Typography color="text.secondary" sx={{ mt: 0.75 }}>Sign in to your IPGUARD workspace.</Typography>
              </Box>
              {error && <Alert severity="error" role="alert">{error}</Alert>}
              <Box component="form" onSubmit={handleSubmit} noValidate>
                <Stack spacing={2.25}>
                  <TextField label="Email address" type="email" autoComplete="username" value={email} onChange={(event) => setEmail(event.target.value)} required fullWidth autoFocus />
                  <TextField label="Password" type="password" autoComplete="current-password" value={password} onChange={(event) => setPassword(event.target.value)} required fullWidth />
                  <Button type="submit" variant="contained" size="large" endIcon={<ArrowForward />} disabled={busy || !email || !password} sx={{ mt: 0.5, py: 1.25 }}>
                    {busy ? 'Signing in…' : 'Sign in'}
                  </Button>
                </Stack>
              </Box>
              <Typography variant="caption" color="text.secondary" textAlign="center">Forgot your password? Contact your administrator.</Typography>
              <Typography variant="caption" color="text.secondary" textAlign="center">Your session is secured by your organization’s sign-in service.</Typography>
            </Stack>
          </CardContent>
        </Card>
      </Box>
      <Tooltip title="About IPGUARD">
        <IconButton
          aria-label="About IPGUARD"
          onClick={() => setAboutOpen(true)}
          sx={{
            position: 'fixed',
            left: 16,
            bottom: 16,
            zIndex: (theme) => theme.zIndex.modal + 1,
            width: 40,
            height: 40,
            border: '1px solid',
            borderColor: 'primary.main',
            color: 'primary.dark',
            bgcolor: 'background.paper',
            boxShadow: 1,
            '&:hover': { bgcolor: 'primary.light' },
          }}
        >
          <InfoOutlined fontSize="small" />
        </IconButton>
      </Tooltip>
      <Dialog open={aboutOpen} onClose={() => setAboutOpen(false)} fullWidth maxWidth="sm" scroll="paper">
        <DialogTitle sx={{ pr: 7 }}>
          About IPGUARD
          <IconButton
            aria-label="Close about IPGUARD"
            onClick={() => setAboutOpen(false)}
            sx={{ position: 'absolute', right: 8, top: 8, color: 'text.secondary' }}
          >
            <Close />
          </IconButton>
        </DialogTitle>
        <DialogContent dividers sx={{ py: 2.5 }}>
          <Stack spacing={2}>
            <Box>
              <Typography variant="subtitle1" component="h2" fontWeight={600}>IPGUARD</Typography>
              <Typography color="text.secondary">A workspace for pharmaceutical patent operations. Certificate MVP.</Typography>
            </Box>
            <Box>
              <Typography variant="subtitle1" component="h2" fontWeight={600}>First run</Typography>
              <Typography color="text.secondary">
                If no users exist, an administrator is created from BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_DISPLAY_NAME and BOOTSTRAP_ADMIN_PASSWORD in .env. Changing these later does not update an existing account.
              </Typography>
            </Box>
            <Box>
              <Typography variant="subtitle1" component="h2" fontWeight={600}>Sign-in and account security</Typography>
              <Typography color="text.secondary">
                Sign in with that email and password. After 5 consecutive failed attempts, the account locks and an administrator must unlock it.
              </Typography>
            </Box>
            <Box>
              <Typography variant="subtitle1" component="h2" fontWeight={600}>What works</Typography>
              <Box component="ul" sx={{ my: 0.5, pl: 2.5, color: 'text.secondary', '& li': { mb: 0.25 } }}>
                <Typography component="li">Command Center verification, deadline and unassigned-task queues</Typography>
                <Typography component="li">Portfolios, products, patents and patent families</Typography>
                <Typography component="li">Protection timeline and legal matters</Typography>
                <Typography component="li">Tasks and deadlines</Typography>
                <Typography component="li">User and role administration (administrator access)</Typography>
              </Box>
            </Box>
            <Typography color="text.secondary">Planning information only. Not legal advice or launch clearance.</Typography>
          </Stack>
        </DialogContent>
      </Dialog>
    </Box>
  );
}
