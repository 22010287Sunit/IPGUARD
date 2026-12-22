import { useMemo, useState, type MouseEvent } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  Alert,
  Box,
  Button,
  Chip,
  IconButton,
  Menu,
  MenuItem,
  Paper,
  Snackbar,
  Stack,
  TablePagination,
  Typography,
} from '@mui/material';
import {
  Add,
  BlockOutlined,
  CheckCircleOutline,
  HelpOutline,
  LockOpenOutlined,
  LockOutlined,
  MoreVert,
  VpnKeyOutlined,
} from '@mui/icons-material';
import { PageHeader } from '../../components/common/PageHeader';
import { DataTable, type DataColumn } from '../../components/common/DataTable';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LoadingState } from '../../components/common/LoadingState';
import { ErrorState, RetryButton } from '../../components/common/ErrorState';
import { EmptyState } from '../../components/common/EmptyState';
import { SearchField } from '../../components/common/SearchField';
import { ConfirmationDialog } from '../../components/common/ConfirmationDialog';
import { getApiErrorMessage } from '../../api/apiErrors';
import { useAuth } from '../auth/AuthProvider';
import { CreateUserDialog } from './components/CreateUserDialog';
import { ManageRolesDialog } from './components/ManageRolesDialog';
import { ResetPasswordDialog } from './components/ResetPasswordDialog';
import { useAdminUserMutations, useAdminUsers } from './hooks/useAdminUsers';
import type { AccountStatus, AdminUser, UserRoleAssignment } from './types';

type RowAction = 'disable' | 'enable' | 'unlock' | 'require-password-change';
type PendingAction = { user: AdminUser; action: RowAction };
type Notice = { message: string; severity: 'success' | 'error' };

function formatDate(value: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  return Number.isNaN(date.valueOf()) ? '—' : date.toLocaleString();
}

function roleScope(assignment: UserRoleAssignment): string {
  if (assignment.scopeType === 'GLOBAL') return 'Global';
  if (assignment.scopeType === 'MATTER') return `Matter ${assignment.matterId ?? '—'}`;
  return `Portfolio ${assignment.portfolioId ?? '—'}`;
}

function StatusIcon({ status }: { status: AccountStatus }) {
  if (status === 'ACTIVE') return <CheckCircleOutline fontSize="small" aria-hidden="true" />;
  if (status === 'DISABLED') return <BlockOutlined fontSize="small" aria-hidden="true" />;
  if (status === 'LOCKED') return <LockOutlined fontSize="small" aria-hidden="true" />;
  return <HelpOutline fontSize="small" aria-hidden="true" />;
}

function statusColor(status: AccountStatus): 'success' | 'default' | 'error' | 'warning' {
  if (status === 'ACTIVE') return 'success';
  if (status === 'LOCKED') return 'error';
  if (status === 'INVITED') return 'warning';
  return 'default';
}

function actionTitle(action: RowAction): string {
  if (action === 'disable') return 'Disable user?';
  if (action === 'enable') return 'Enable user?';
  if (action === 'unlock') return 'Unlock user?';
  return 'Require password change?';
}

function actionMessage(action: RowAction, user: AdminUser): string {
  if (action === 'disable') return `Disable ${user.displayName}? They will not be able to sign in.`;
  if (action === 'enable') return `Enable ${user.displayName}'s account?`;
  if (action === 'unlock') return `Unlock ${user.displayName}? They will be required to set a new password.`;
  return `Require ${user.displayName} to choose a new password at their next sign-in?`;
}

export function AdminUsersPage() {
  const { user: currentUser } = useAuth();
  const queryClient = useQueryClient();
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(25);
  const [search, setSearch] = useState('');
  const [menuAnchor, setMenuAnchor] = useState<HTMLElement | null>(null);
  const [menuUser, setMenuUser] = useState<AdminUser | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [resetUser, setResetUser] = useState<AdminUser | null>(null);
  const [rolesUser, setRolesUser] = useState<AdminUser | null>(null);
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(null);
  const [notice, setNotice] = useState<Notice | null>(null);
  const usersQuery = useAdminUsers(page, size);
  const mutations = useAdminUserMutations();

  const visibleUsers = useMemo(() => {
    const users = usersQuery.data?.content ?? [];
    const term = search.trim().toLocaleLowerCase();
    if (!term) return users;
    return users.filter((item) => item.displayName.toLocaleLowerCase().includes(term) || item.email.toLocaleLowerCase().includes(term));
  }, [usersQuery.data?.content, search]);

  function invalidateList() {
    void queryClient.invalidateQueries({ queryKey: ['admin-users'] });
  }

  function openRowMenu(event: MouseEvent<HTMLElement>, row: AdminUser) {
    setMenuAnchor(event.currentTarget);
    setMenuUser(row);
  }

  function closeRowMenu() {
    setMenuAnchor(null);
    setMenuUser(null);
  }

  function chooseAction(action: RowAction) {
    if (!menuUser) return;
    setPendingAction({ user: menuUser, action });
    closeRowMenu();
  }

  async function confirmAction() {
    if (!pendingAction) return;
    const { user: target, action } = pendingAction;
    try {
      if (action === 'disable' || action === 'enable') {
        await mutations.setStatus.mutateAsync({ userId: target.userId, status: action === 'disable' ? 'DISABLED' : 'ACTIVE' });
      } else if (action === 'unlock') {
        await mutations.unlock.mutateAsync(target.userId);
      } else {
        await mutations.requirePasswordChange.mutateAsync(target.userId);
      }
      const messages: Record<RowAction, string> = {
        disable: 'User disabled.',
        enable: 'User enabled.',
        unlock: 'User unlocked and required to change their password.',
        'require-password-change': 'Password change required at next sign-in.',
      };
      setNotice({ message: messages[action], severity: 'success' });
    } catch (error) {
      setNotice({ message: getApiErrorMessage(error), severity: 'error' });
    } finally {
      setPendingAction(null);
    }
  }

  function showRoleAction(message: string) {
    setNotice({ message, severity: 'success' });
  }

  const columns: DataColumn<AdminUser>[] = [
    {
      key: 'name',
      header: 'Name',
      render: (row) => <Stack spacing={0.25}><Typography variant="body2" fontWeight={600}>{row.displayName}</Typography>{row.userId === currentUser?.userId && <Typography variant="caption" color="text.secondary">Your account</Typography>}</Stack>,
    },
    { key: 'email', header: 'Email', render: (row) => <Typography variant="body2">{row.email}</Typography> },
    {
      key: 'status',
      header: 'Status',
      render: (row) => <Stack direction="row" spacing={0.75} alignItems="center"><StatusIcon status={row.accountStatus} /><StatusBadge label={row.accountStatus} color={statusColor(row.accountStatus)} /></Stack>,
    },
    {
      key: 'flags',
      header: 'Flags',
      render: (row) => <Stack spacing={0.5} alignItems="flex-start">
        {row.mustChangePassword && <Chip size="small" color="warning" label="Password change required" icon={<VpnKeyOutlined />} />}
        {row.failedLoginAttempts > 0 && <Chip size="small" variant="outlined" label={`${row.failedLoginAttempts} failed ${row.failedLoginAttempts === 1 ? 'attempt' : 'attempts'}`} />}
        {!row.mustChangePassword && row.failedLoginAttempts === 0 && <Typography variant="body2" color="text.secondary">—</Typography>}
      </Stack>,
    },
    {
      key: 'roles',
      header: 'Roles',
      render: (row) => row.roleAssignments.length === 0 ? <Typography variant="body2" color="text.secondary">—</Typography> : <Stack direction="row" gap={0.5} useFlexGap flexWrap="wrap">
        {row.roleAssignments.map((assignment) => <Chip key={assignment.assignmentId} size="small" variant="outlined" label={`${assignment.roleKey} · ${roleScope(assignment)}${assignment.expiresAt ? ` · Until ${new Date(assignment.expiresAt).toLocaleDateString()}` : ''}`} />)}
      </Stack>,
    },
    { key: 'lastLogin', header: 'Last login', render: (row) => <Typography variant="body2" color="text.secondary">{formatDate(row.lastLoginAt)}</Typography> },
    { key: 'created', header: 'Created', render: (row) => <Typography variant="body2" color="text.secondary">{formatDate(row.createdAt)}</Typography> },
    {
      key: 'actions',
      header: 'Actions',
      align: 'right',
      render: (row) => row.userId === currentUser?.userId ? <Typography variant="caption" color="text.secondary">—</Typography> : (
        <IconButton aria-label={`Actions for ${row.displayName}`} size="small" onClick={(event) => openRowMenu(event, row)}>
          <MoreVert fontSize="small" />
        </IconButton>
      ),
    },
  ];

  if (usersQuery.isLoading) return <LoadingState label="Loading users…" />;
  if (usersQuery.isError) return <ErrorState message={getApiErrorMessage(usersQuery.error)} action={<RetryButton onRetry={() => void usersQuery.refetch()} />} />;
  const userPage = usersQuery.data;
  if (!userPage || userPage.totalElements === 0) {
    return <Stack spacing={3}>
      <PageHeader title="Administration" description="Manage workspace users, access and password recovery." action={<Button variant="contained" startIcon={<Add />} onClick={() => setCreateOpen(true)}>Create user</Button>} />
      <Paper variant="outlined" sx={{ borderRadius: 3 }}><EmptyState title="No users yet" description="Create a user to grant access to this workspace." /></Paper>
      <CreateUserDialog open={createOpen} onClose={() => setCreateOpen(false)} onCreated={() => { invalidateList(); setNotice({ message: 'User created. They must change this password at first login.', severity: 'success' }); }} />
      <Snackbar open={Boolean(notice)} autoHideDuration={6000} onClose={() => setNotice(null)} anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}>
        <Alert severity={notice?.severity ?? 'success'} onClose={() => setNotice(null)}>{notice?.message}</Alert>
      </Snackbar>
    </Stack>;
  }

  return (
    <Stack spacing={3}>
      <PageHeader title="Administration" description="Manage workspace users, access and password recovery." action={<Button variant="contained" startIcon={<Add />} onClick={() => setCreateOpen(true)}>Create user</Button>} />
      <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ sm: 'center' }} gap={1.5}>
        <Box>
          <Typography variant="subtitle1" fontWeight={600}>Users</Typography>
          <Typography variant="body2" color="text.secondary">Search filters this page only.</Typography>
        </Box>
        <SearchField value={search} onChange={setSearch} placeholder="Search this page by name or email" fullWidth />
      </Stack>
      <DataTable columns={columns} rows={visibleUsers} getRowId={(row) => row.userId} emptyMessage="No users on this page match your search." />
      <TablePagination
        component="div"
        count={userPage.totalElements}
        page={page}
        onPageChange={(_, nextPage) => setPage(nextPage)}
        rowsPerPage={size}
        onRowsPerPageChange={(event) => { setSize(Number(event.target.value)); setPage(0); }}
        rowsPerPageOptions={[10, 25, 50, 100]}
        labelRowsPerPage="Rows per page"
      />

      <Menu anchorEl={menuAnchor} open={Boolean(menuAnchor && menuUser)} onClose={closeRowMenu}>
        {menuUser?.accountStatus === 'ACTIVE' && <MenuItem onClick={() => chooseAction('disable')}>Disable</MenuItem>}
        {menuUser?.accountStatus === 'DISABLED' && <MenuItem onClick={() => chooseAction('enable')}>Enable</MenuItem>}
        {menuUser?.accountStatus === 'LOCKED' && <MenuItem onClick={() => chooseAction('unlock')}><LockOpenOutlined fontSize="small" sx={{ mr: 1 }} />Unlock</MenuItem>}
        {menuUser?.accountStatus === 'ACTIVE' && <MenuItem onClick={() => chooseAction('require-password-change')}>Require password change</MenuItem>}
        {(menuUser?.accountStatus === 'ACTIVE' || menuUser?.accountStatus === 'LOCKED') && <MenuItem onClick={() => { setResetUser(menuUser); closeRowMenu(); }}>Reset password</MenuItem>}
        <MenuItem onClick={() => { setRolesUser(menuUser); closeRowMenu(); }}>Manage roles</MenuItem>
      </Menu>

      <ConfirmationDialog
        open={Boolean(pendingAction)}
        title={pendingAction ? actionTitle(pendingAction.action) : ''}
        message={pendingAction ? actionMessage(pendingAction.action, pendingAction.user) : ''}
        confirmLabel={pendingAction?.action === 'disable' ? 'Disable user' : pendingAction?.action === 'enable' ? 'Enable user' : pendingAction?.action === 'unlock' ? 'Unlock user' : 'Require change'}
        onCancel={() => setPendingAction(null)}
        onConfirm={() => void confirmAction()}
        busy={mutations.setStatus.isPending || mutations.unlock.isPending || mutations.requirePasswordChange.isPending}
      />
      <CreateUserDialog open={createOpen} onClose={() => setCreateOpen(false)} onCreated={() => { invalidateList(); setNotice({ message: 'User created. They must change this password at first login.', severity: 'success' }); }} />
      <ResetPasswordDialog
        open={Boolean(resetUser)}
        userId={resetUser?.userId ?? null}
        userName={resetUser?.displayName ?? ''}
        onClose={() => setResetUser(null)}
        onReset={() => { invalidateList(); setNotice({ message: 'Temporary password set. The user must change it at next login.', severity: 'success' }); }}
      />
      <ManageRolesDialog open={Boolean(rolesUser)} user={rolesUser} onClose={() => setRolesUser(null)} onChanged={showRoleAction} />
      <Snackbar open={Boolean(notice)} autoHideDuration={6000} onClose={() => setNotice(null)} anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}>
        <Alert severity={notice?.severity ?? 'success'} onClose={() => setNotice(null)}>{notice?.message}</Alert>
      </Snackbar>
    </Stack>
  );
}
