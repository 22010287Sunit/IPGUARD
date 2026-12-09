import { useState } from 'react';
import { NavLink, Outlet, useLocation } from 'react-router-dom';
import { Alert, AppBar, Avatar, Box, Divider, Drawer, IconButton, List, ListItemButton, ListItemIcon, ListItemText, Snackbar, Stack, Toolbar, Tooltip, Typography, useMediaQuery } from '@mui/material';
import { Menu, Close, LogoutOutlined } from '@mui/icons-material';
import { useTheme } from '@mui/material/styles';
import { useAuth } from '../features/auth/AuthProvider';
import { getApiErrorMessage } from '../api/apiErrors';
import { navigationItems } from './navigation';

const drawerWidth = 276;

export function AppShell() {
  const { user, logout } = useAuth();
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const location = useLocation();
  const [mobileOpen, setMobileOpen] = useState(false);
  const [logoutError, setLogoutError] = useState('');
  const visibleItems = navigationItems.filter((item) => !item.adminOnly || user?.roles.includes('ADMIN'));

  async function handleLogout() {
    setLogoutError('');
    try {
      await logout();
    } catch (error) {
      setLogoutError(getApiErrorMessage(error));
    }
  }

  const drawerContent = (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%', bgcolor: 'background.paper', color: 'text.primary' }}>
      <Toolbar sx={{ minHeight: '72px !important', px: 2.5, gap: 1.5 }}>
        <Box sx={{ width: 38, height: 38, display: 'grid', placeItems: 'center', bgcolor: 'primary.main', color: 'primary.contrastText', borderRadius: 2, fontWeight: 600 }}>IP</Box>
        <Box sx={{ flex: 1 }}>
          <Typography fontWeight={600} letterSpacing="0.1em" lineHeight={1.2}>IPGUARD</Typography>
          <Typography variant="caption" color="text.secondary">IP intelligence workspace</Typography>
        </Box>
        {isMobile && <IconButton aria-label="Close navigation" onClick={() => setMobileOpen(false)}><Close /></IconButton>}
      </Toolbar>
      <Divider sx={{ borderColor: 'divider', mx: 2 }} />
      <Typography variant="overline" color="text.secondary" sx={{ px: 3, pt: 2.5, pb: 1, letterSpacing: '0.12em' }}>WORKSPACE</Typography>
      <List sx={{ px: 1.5, py: 0, flex: 1 }}>
        {visibleItems.map((item) => {
          const Icon = item.icon;
          return (
            <ListItemButton
              key={item.path}
              component={NavLink}
              to={item.path}
              onClick={() => setMobileOpen(false)}
              selected={location.pathname === item.path}
              sx={{ minHeight: 44, mb: 0.4, '& .MuiListItemIcon-root': { color: 'inherit' }, '&:hover': { bgcolor: 'action.hover' } }}
            >
              <ListItemIcon sx={{ minWidth: 38 }}><Icon fontSize="small" /></ListItemIcon>
              <ListItemText primary={item.label} primaryTypographyProps={{ fontSize: 13.5, fontWeight: location.pathname === item.path ? 600 : 500 }} />
            </ListItemButton>
          );
        })}
      </List>
      <Box sx={{ mx: 2, mb: 2, p: 1.75, bgcolor: 'background.default', border: '1px solid', borderColor: 'divider', borderRadius: 2.5 }}>
        <Typography variant="caption" color="text.secondary">INSTALLATION</Typography>
        <Typography variant="body2" fontWeight={600} sx={{ mt: 0.35 }}>Private workspace</Typography>
      </Box>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh', bgcolor: 'background.default', color: 'text.primary' }}>
      <Drawer
        variant={isMobile ? 'temporary' : 'permanent'}
        open={isMobile ? mobileOpen : true}
        onClose={() => setMobileOpen(false)}
        ModalProps={{ keepMounted: true }}
        sx={{ width: isMobile ? undefined : drawerWidth, flexShrink: 0, '& .MuiDrawer-paper': { width: drawerWidth, boxSizing: 'border-box', border: 0, position: isMobile ? 'fixed' : 'relative' } }}
      >
        {drawerContent}
      </Drawer>
      <Box sx={{ flex: 1, minWidth: 0, display: 'flex', flexDirection: 'column' }}>
        <AppBar position="sticky" color="inherit" elevation={0}>
          <Toolbar sx={{ minHeight: '72px !important', px: { xs: 2, md: 4 }, gap: 1.5 }}>
            {isMobile && <IconButton aria-label="Open navigation" edge="start" onClick={() => setMobileOpen(true)}><Menu /></IconButton>}
            <Box sx={{ flex: 1 }}>
              <Typography variant="body2" color="text.secondary">Workspace / <Box component="span" color="text.primary" fontWeight={600}>{visibleItems.find((item) => item.path === location.pathname)?.label ?? 'IPGUARD'}</Box></Typography>
            </Box>
            <Tooltip title={user?.displayName ?? ''}>
              <Avatar sx={{ width: 34, height: 34, bgcolor: 'primary.light', color: 'primary.dark', fontSize: 13, fontWeight: 600 }}>{user?.displayName?.slice(0, 1).toUpperCase() ?? 'U'}</Avatar>
            </Tooltip>
            <Box sx={{ display: { xs: 'none', sm: 'block' }, minWidth: 0, maxWidth: 180 }}>
              <Typography variant="body2" fontWeight={600} noWrap>{user?.displayName}</Typography>
              <Typography variant="caption" color="text.secondary">Signed in</Typography>
            </Box>
            <IconButton aria-label="Sign out" onClick={handleLogout} size="small"><LogoutOutlined fontSize="small" /></IconButton>
          </Toolbar>
        </AppBar>
        <Box component="main" sx={{ width: '100%', maxWidth: 1600, mx: 'auto', px: { xs: 2, sm: 3, lg: 5 }, py: { xs: 3, md: 4 }, flex: 1 }}>
          <Outlet />
        </Box>
        <Box component="footer" sx={{ px: { xs: 2, sm: 3, lg: 5 }, py: 2, borderTop: '1px solid', borderColor: 'divider' }}>
          <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" gap={0.5}>
            <Typography variant="caption" color="text.secondary">IPGUARD · Private installation</Typography>
            <Typography variant="caption" color="text.secondary">Planning information only · Qualified legal review required</Typography>
          </Stack>
        </Box>
      </Box>
      <Snackbar open={Boolean(logoutError)} autoHideDuration={6000} onClose={() => setLogoutError('')} anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}>
        <Alert onClose={() => setLogoutError('')} severity="error" variant="filled">{logoutError}</Alert>
      </Snackbar>
    </Box>
  );
}
