import { useRef, useState } from 'react';
import { Alert, Box, Button, Chip, FormControl, InputLabel, MenuItem, Select, Stack, TextField, Typography } from '@mui/material';
import { useAdminUserMutations, useRoleAssignmentOptions } from '../hooks/useAdminUsers';
import type { AdminUser, RoleScope, UserRoleAssignment } from '../types';
import { apiErrorMessageForCode, getApiErrorCode, getApiErrorMessage } from '../../../api/apiErrors';
import { ConfirmationDialog } from '../../../components/common/ConfirmationDialog';
import { FormDialog } from '../../../components/common/FormDialog';

interface ManageRolesDialogProps {
  open: boolean;
  user: AdminUser | null;
  onClose: () => void;
  onChanged: (message: string) => void;
}

function assignmentScope(assignment: UserRoleAssignment): string {
  if (assignment.scopeType === 'GLOBAL') return 'Global';
  if (assignment.scopeType === 'MATTER') return `Matter ${assignment.matterId ?? '—'}`;
  return `Portfolio ${assignment.portfolioId ?? '—'}`;
}

function formatDate(value: string | null): string {
  if (!value) return '';
  const date = new Date(value);
  return Number.isNaN(date.valueOf()) ? value : date.toLocaleString();
}

export function ManageRolesDialog({ open, user, onClose, onChanged }: ManageRolesDialogProps) {
  const [scopeType, setScopeType] = useState<RoleScope>('GLOBAL');
  const [roleKey, setRoleKey] = useState('IP_MANAGER');
  const [scopeResourceId, setScopeResourceId] = useState('');
  const [expiresAt, setExpiresAt] = useState('');
  const [error, setError] = useState('');
  const [assignmentToRevoke, setAssignmentToRevoke] = useState<UserRoleAssignment | null>(null);
  const grantInFlight = useRef(false);
  const mutations = useAdminUserMutations();
  const roleOptionsQuery = useRoleAssignmentOptions(open);
  const roleAssignments = user?.roleAssignments ?? [];
  const roleOptions = roleOptionsQuery.data?.grantableRolesByScope ?? {};
  const availableScopes = (Object.keys(roleOptions) as RoleScope[]).filter((scope) => (roleOptions[scope]?.length ?? 0) > 0);
  const allowedRoles = roleOptions[scopeType] ?? [];

  function resetForm() {
    setScopeType('GLOBAL');
    setRoleKey('IP_MANAGER');
    setScopeResourceId('');
    setExpiresAt('');
    setError('');
    setAssignmentToRevoke(null);
  }

  function close() {
    if (mutations.createRoleAssignment.isPending || mutations.revokeRoleAssignment.isPending) return;
    resetForm();
    onClose();
  }

  async function grantRole() {
    if (grantInFlight.current) return;
    grantInFlight.current = true;
    setError('');
    try {
      if (!user) return;
      if (roleOptionsQuery.isError || allowedRoles.length === 0 || !allowedRoles.includes(roleKey)) {
        setError('No grantable role is available for the selected scope. Refresh and try again.');
        return;
      }
      const parsedPortfolioId = Number(scopeResourceId);
      const parsedMatterId = Number(scopeResourceId);
      if (scopeType === 'PORTFOLIO' && (!Number.isSafeInteger(parsedPortfolioId) || parsedPortfolioId <= 0)) {
        setError('Enter a valid numeric Portfolio ID.');
        return;
      }
      if (scopeType === 'MATTER' && (!Number.isSafeInteger(parsedMatterId) || parsedMatterId <= 0)) {
        setError('Enter a valid numeric Matter ID.');
        return;
      }
      await mutations.createRoleAssignment.mutateAsync({
        userId: user.userId,
        request: {
          roleKey,
          scopeType,
          ...(scopeType === 'PORTFOLIO' ? { portfolioId: parsedPortfolioId } : {}),
          ...(scopeType === 'MATTER' ? { matterId: parsedMatterId } : {}),
          ...(expiresAt ? { expiresAt: new Date(expiresAt).toISOString() } : {}),
        },
      });
      resetForm();
      onChanged('Role assigned.');
      onClose();
    } catch (requestError) {
      setError(getApiErrorMessage(requestError));
    } finally {
      grantInFlight.current = false;
    }
  }

  async function revokeRole() {
    if (!assignmentToRevoke) return;
    setError('');
    try {
      await mutations.revokeRoleAssignment.mutateAsync(assignmentToRevoke.assignmentId);
      setAssignmentToRevoke(null);
      resetForm();
      onChanged('Role assignment revoked.');
      onClose();
    } catch (requestError) {
      setAssignmentToRevoke(null);
      const code = getApiErrorCode(requestError);
      setError(code ? apiErrorMessageForCode(code) : getApiErrorMessage(requestError));
    }
  }

  return (
    <>
      <FormDialog open={open} title={`Manage roles${user ? ` · ${user.displayName}` : ''}`} submitLabel="Grant role" onClose={close} onSubmit={() => void grantRole()} busy={roleOptionsQuery.isLoading || mutations.createRoleAssignment.isPending || mutations.revokeRoleAssignment.isPending}>
        <Stack spacing={2.25}>
          {error && <Alert severity="error" role="alert">{error}</Alert>}
          {roleOptionsQuery.isError && <Alert severity="error" role="alert">Could not load the roles you are authorized to grant.</Alert>}
          {roleOptionsQuery.isLoading && <Typography variant="body2" color="text.secondary">Loading grantable roles…</Typography>}
          <Typography variant="subtitle2">Current assignments</Typography>
          {roleAssignments.length === 0 ? (
            <Typography variant="body2" color="text.secondary">No role assignments for this user.</Typography>
          ) : (
            <Stack spacing={1}>
              {roleAssignments.map((assignment) => (
                <Stack key={assignment.assignmentId} direction={{ xs: 'column', sm: 'row' }} alignItems={{ sm: 'center' }} justifyContent="space-between" gap={1} sx={{ p: 1.25, border: '1px solid', borderColor: 'divider', borderRadius: 2 }}>
                  <Box>
                    <Stack direction="row" gap={0.75} flexWrap="wrap" alignItems="center">
                      <Chip size="small" label={assignment.roleKey} />
                      <Typography variant="body2" color="text.secondary">{assignmentScope(assignment)}</Typography>
                    </Stack>
                    {assignment.expiresAt && <Typography variant="caption" color="text.secondary">Expires {formatDate(assignment.expiresAt)}</Typography>}
                  </Box>
                  <Button color="error" size="small" onClick={() => setAssignmentToRevoke(assignment)} disabled={mutations.revokeRoleAssignment.isPending}>Revoke</Button>
                </Stack>
              ))}
            </Stack>
          )}
          <Typography variant="subtitle2" sx={{ pt: 0.75 }}>Grant a role</Typography>
          <FormControl fullWidth size="small">
            <InputLabel id="role-scope-label">Scope</InputLabel>
            <Select
              labelId="role-scope-label"
              label="Scope"
              value={scopeType}
              onChange={(event) => {
                const nextScope = event.target.value as RoleScope;
                setScopeType(nextScope);
                const nextRoles = roleOptions[nextScope] ?? [];
                if (!nextRoles.includes(roleKey)) setRoleKey(nextRoles[0] ?? '');
              }}
            >
              {availableScopes.map((scope) => <MenuItem key={scope} value={scope}>{scope === 'GLOBAL' ? 'Global' : scope === 'MATTER' ? 'Matter' : 'Portfolio'}</MenuItem>)}
            </Select>
          </FormControl>
          <FormControl fullWidth size="small">
            <InputLabel id="role-key-label">Role</InputLabel>
            <Select labelId="role-key-label" label="Role" value={roleKey} onChange={(event) => setRoleKey(event.target.value)}>
              {allowedRoles.map((role) => <MenuItem key={role} value={role}>{role}</MenuItem>)}
            </Select>
          </FormControl>
          {scopeType === 'PORTFOLIO' && <TextField label="Portfolio ID" type="number" size="small" value={scopeResourceId} onChange={(event) => setScopeResourceId(event.target.value)} inputProps={{ min: 1, step: 1 }} required fullWidth />}
          {scopeType === 'MATTER' && <TextField label="Matter ID" type="number" size="small" value={scopeResourceId} onChange={(event) => setScopeResourceId(event.target.value)} inputProps={{ min: 1, step: 1 }} required fullWidth />}
          <TextField label="Expiry date (optional)" type="datetime-local" size="small" value={expiresAt} onChange={(event) => setExpiresAt(event.target.value)} InputLabelProps={{ shrink: true }} fullWidth />
        </Stack>
      </FormDialog>
      <ConfirmationDialog
        open={Boolean(assignmentToRevoke)}
        title="Revoke role assignment?"
        message={assignmentToRevoke ? `Revoke ${assignmentToRevoke.roleKey} for ${assignmentScope(assignmentToRevoke)}?` : ''}
        confirmLabel="Revoke role"
        onCancel={() => setAssignmentToRevoke(null)}
        onConfirm={() => void revokeRole()}
        busy={mutations.revokeRoleAssignment.isPending}
      />
    </>
  );
}
