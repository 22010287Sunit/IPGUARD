import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient, useQueries } from '@tanstack/react-query';
import { Add, ArrowBack, Check, OpenInNew, ThumbDown } from '@mui/icons-material';
import { Alert, Autocomplete, Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Stack, TextField, Typography } from '@mui/material';
import { useNavigate, useParams } from 'react-router-dom';
import { getApiErrorMessage } from '../../api/apiErrors';
import { DataTable, type DataColumn } from '../../components/common/DataTable';
import { EmptyState } from '../../components/common/EmptyState';
import { ErrorState, RetryButton } from '../../components/common/ErrorState';
import { LoadingState } from '../../components/common/LoadingState';
import { PageHeader } from '../../components/common/PageHeader';
import { SearchField } from '../../components/common/SearchField';
import { StatusBadge } from '../../components/common/StatusBadge';
import { useAuth } from '../auth/AuthProvider';
import { canEditGroupB, useDebouncedValue } from '../group-b/hooks';
import { patentFamilyApi, type FamilyMember, type Patent, type PatentFamily } from './api';

function familyError(error: unknown): string {
  const status = (error as { response?: { status?: number } })?.response?.status;
  if (status === 401) return 'Your session has expired. Sign in again to continue.';
  if (status === 403) return 'You do not have permission to view or change this family in your current scope.';
  if (status === 409) return serverConflictMessage(error) ?? 'The requested change conflicts with an existing record.';
  if (status === 400 || status === 422) return 'Check the required values and limits, then try again.';
  return getApiErrorMessage(error);
}

function serverConflictMessage(error: unknown): string | undefined {
  const body = (error as { response?: { data?: Record<string, unknown> } })?.response?.data;
  if (!body) return undefined;
  const fieldErrors = body.fieldErrors as Record<string, unknown> | undefined;
  const errors = body.errors as Record<string, unknown> | undefined;
  const fieldMessage = fieldErrors?.name ?? errors?.name;
  if (typeof fieldMessage === 'string' && fieldMessage.trim()) return fieldMessage;
  const detail = [body.detail, body.message, body.error].find((value) => typeof value === 'string' && value.trim());
  if (typeof detail !== 'string') return undefined;
  // The current global handler returns this generic detail for both unique constraints;
  // use the operation-specific fallback instead of presenting it as field guidance.
  if (detail === 'A resource conflicts with an existing database constraint.') return undefined;
  return detail;
}

function httpStatus(error: unknown): number | undefined {
  return (error as { response?: { status?: number } })?.response?.status;
}

function CreateFamilyDialog({ open, busy, error, onClose, onCreate }: {
  open: boolean; busy: boolean; error: unknown; onClose: () => void; onCreate: (name: string, description: string) => void;
}) {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const nameConflict = error != null && httpStatus(error) === 409
    ? serverConflictMessage(error) ?? 'A family with this name already exists. Choose a different name.'
    : undefined;
  useEffect(() => { if (open) { setName(''); setDescription(''); } }, [open]);
  return <Dialog open={open} onClose={busy ? undefined : onClose} fullWidth maxWidth="sm">
    <DialogTitle>Create patent family</DialogTitle>
    <DialogContent><Stack spacing={2} sx={{ pt: 1 }}>
      {error != null && !nameConflict && <Alert severity="error">{familyError(error)}</Alert>}
      <TextField label="Family name" value={name} onChange={(e) => setName(e.target.value)} required error={Boolean(nameConflict)} helperText={nameConflict} inputProps={{ maxLength: 200 }} autoFocus />
      <TextField label="Description" value={description} onChange={(e) => setDescription(e.target.value)} multiline minRows={3} />
    </Stack></DialogContent>
    <DialogActions><Button onClick={onClose} disabled={busy}>Cancel</Button><Button variant="contained" onClick={() => onCreate(name.trim(), description.trim())} disabled={busy || !name.trim()}>Create family</Button></DialogActions>
  </Dialog>;
}

function AddMemberDialog({ familyId, open, busy, error, onClose, onAdd }: {
  familyId: number; open: boolean; busy: boolean; error: unknown; onClose: () => void;
  onAdd: (request: { patentId: number; membershipBasis: string; sourceReferenceId: number | null }) => void;
}) {
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [selected, setSelected] = useState<Patent | null>(null);
  const [basis, setBasis] = useState('');
  const [sourceId, setSourceId] = useState('');
  const addMemberError = error != null && httpStatus(error) === 409
    ? serverConflictMessage(error) ?? 'This patent is already a member of this family.'
    : error != null ? familyError(error) : undefined;
  const patents = useQuery({ queryKey: ['patent-family-patent-picker', debouncedSearch], queryFn: () => patentFamilyApi.patents(debouncedSearch), enabled: open });
  useEffect(() => { if (open) { setSearch(''); setSelected(null); setBasis(''); setSourceId(''); } }, [open, familyId]);
  const submit = () => {
    const parsedSource = sourceId.trim() ? Number(sourceId) : null;
    if (parsedSource !== null && (!Number.isSafeInteger(parsedSource) || parsedSource < 1)) return;
    if (selected && basis.trim()) onAdd({ patentId: selected.id, membershipBasis: basis.trim(), sourceReferenceId: parsedSource });
  };
  return <Dialog open={open} onClose={busy ? undefined : onClose} fullWidth maxWidth="sm">
    <DialogTitle>Add patent to family</DialogTitle>
    <DialogContent><Stack spacing={2} sx={{ pt: 1 }}>
      {addMemberError && <Alert severity="error">{addMemberError}</Alert>}
      <SearchField value={search} onChange={setSearch} placeholder="Search patents" fullWidth />
      {patents.isError && <Alert severity="error">{familyError(patents.error)}</Alert>}
      <Autocomplete options={patents.data?.content ?? []} value={selected} onChange={(_e, value) => setSelected(value)} filterOptions={(options) => options}
        isOptionEqualToValue={(a, b) => a.id === b.id} getOptionLabel={(p) => `${p.jurisdictionCode} · ${p.recordKind} · ${p.identifierDisplay}`}
        loading={patents.isFetching} noOptionsText={debouncedSearch ? 'No patents found' : 'Search by identifier or title'}
        renderInput={(params) => <TextField {...params} label="Patent" required helperText="Only patents visible to your account can be selected." />} />
      <TextField label="Membership basis" value={basis} onChange={(e) => setBasis(e.target.value)} required inputProps={{ maxLength: 40 }} helperText="Enter the basis for including this patent in the family." />
      <TextField label="Source reference ID" value={sourceId} onChange={(e) => setSourceId(e.target.value)} type="number" inputProps={{ min: 1, step: 1 }} helperText="Optional. Enter an existing source reference ID; no searchable source list is available." />
    </Stack></DialogContent>
    <DialogActions><Button onClick={onClose} disabled={busy}>Cancel</Button><Button variant="contained" onClick={submit} disabled={busy || !selected || !basis.trim() || (Boolean(sourceId.trim()) && (!Number.isSafeInteger(Number(sourceId)) || Number(sourceId) < 1))}>Add to family</Button></DialogActions>
  </Dialog>;
}

export function PatentFamiliesPage() {
  const navigate = useNavigate();
  const { id } = useParams();
  const familyId = id ? Number(id) : null;
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const canReview = (user?.roles ?? []).some((role) => ['IP_MANAGER', 'LEGAL_REVIEWER'].includes(role));
  const client = useQueryClient();
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [createOpen, setCreateOpen] = useState(false);
  const [memberOpen, setMemberOpen] = useState(false);
  const families = useQuery({ queryKey: ['patent-families'], queryFn: () => patentFamilyApi.list(), enabled: familyId === null });
  const family = useQuery({ queryKey: ['patent-families', familyId], queryFn: () => patentFamilyApi.family(familyId!), enabled: familyId !== null && Number.isSafeInteger(familyId) && familyId! > 0 });
  const members = useQuery({ queryKey: ['patent-families', familyId, 'members'], queryFn: () => patentFamilyApi.members(familyId!), enabled: familyId !== null && Number.isSafeInteger(familyId) && familyId! > 0 });
  const memberPatents = useQueries({ queries: (members.data ?? []).map((member) => ({ queryKey: ['patents', 'detail', member.patentId], queryFn: () => patentFamilyApi.patent(member.patentId) })) });
  const [mutationError, setMutationError] = useState<unknown>(null);
  const create = useMutation({ mutationFn: (input: { name: string; description: string | null }) => patentFamilyApi.create(input), onSuccess: async (created) => { await client.invalidateQueries({ queryKey: ['patent-families'] }); setCreateOpen(false); navigate(`/patent-families/${created.familyId}`); } });
  const add = useMutation({ mutationFn: (input: { patentId: number; membershipBasis: string; sourceReferenceId: number | null }) => patentFamilyApi.addMember(familyId!, input), onSuccess: async () => { await client.invalidateQueries({ queryKey: ['patent-families', familyId, 'members'] }); setMemberOpen(false); } });
  const decision = useMutation({ mutationFn: ({ patentId, value }: { patentId: number; value: 'CONFIRMED' | 'REJECTED' }) => patentFamilyApi.decide(familyId!, patentId, value), onSuccess: () => client.invalidateQueries({ queryKey: ['patent-families', familyId, 'members'] }) });
  const runMutation = async (fn: () => Promise<unknown>) => { setMutationError(null); try { await fn(); } catch (e) { setMutationError(e); } };

  if (familyId !== null) {
    if (!Number.isSafeInteger(familyId) || familyId < 1) return <ErrorState title="Invalid family" message="The family identifier is invalid." action={<Button onClick={() => navigate('/patent-families')}>Back to families</Button>} />;
    if (family.isLoading || members.isLoading) return <LoadingState label="Loading patent family…" />;
    if (family.isError) return <ErrorState title="Unable to load family" message={familyError(family.error)} action={<><RetryButton onRetry={() => void family.refetch()} /><Button startIcon={<ArrowBack />} onClick={() => navigate('/patent-families')}>Families</Button></>} />;
    if (members.isError) return <ErrorState title="Unable to load family members" message={familyError(members.error)} action={<RetryButton onRetry={() => void members.refetch()} />} />;
    if (!family.data) return <LoadingState label="Loading patent family…" />;
    const columns: DataColumn<FamilyMember>[] = [
      { key: 'patent', header: 'Patent', render: (row) => { const patent = memberPatents[members.data!.findIndex((m) => m.patentId === row.patentId)]?.data; return <Stack><Typography fontWeight={600}>{patent ? `${patent.jurisdictionCode} · ${patent.recordKind} · ${patent.identifierDisplay}` : `Patent #${row.patentId}`}</Typography>{patent?.title && <Typography variant="caption" color="text.secondary">{patent.title}</Typography>}</Stack>; } },
      { key: 'basis', header: 'Membership basis', render: (row) => row.membershipBasis },
      { key: 'review', header: 'Review state', render: (row) => <StatusBadge label={row.reviewState} /> },
      { key: 'source', header: 'Source reference', render: (row) => row.sourceReferenceId ?? '—' },
      { key: 'actions', header: 'Review', align: 'right', render: (row) => row.reviewState === 'PENDING_REVIEW' && canReview ? <Stack direction="row" justifyContent="flex-end" spacing={1}><Button size="small" startIcon={<Check />} disabled={decision.isPending} onClick={() => void runMutation(() => decision.mutateAsync({ patentId: row.patentId, value: 'CONFIRMED' }))}>Confirm</Button><Button size="small" color="error" startIcon={<ThumbDown />} disabled={decision.isPending} onClick={() => void runMutation(() => decision.mutateAsync({ patentId: row.patentId, value: 'REJECTED' }))}>Reject</Button></Stack> : '—' },
    ];
    return <Stack spacing={3}><PageHeader title={family.data.name} eyebrow="PATENT FAMILY" description={family.data.description || 'Review the patents grouped in this family.'} action={<Stack direction="row" spacing={1}><Button startIcon={<ArrowBack />} onClick={() => navigate('/patent-families')}>All families</Button>{canEdit && <Button variant="contained" startIcon={<Add />} onClick={() => { setMutationError(null); setMemberOpen(true); }}>Add patent</Button>}</Stack>} />
      <Alert severity="info">Family membership does not imply identical status or dates across jurisdictions.</Alert>
      {mutationError != null && <Alert severity="error">{familyError(mutationError)}</Alert>}
      <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>{members.data!.length ? <DataTable columns={columns} rows={members.data!} getRowId={(row) => row.patentId} /> : <EmptyState title="No patents in this family" description="Add a patent to begin documenting the family membership." />}</Paper>
      <AddMemberDialog familyId={familyId} open={memberOpen} busy={add.isPending} error={add.error} onClose={() => setMemberOpen(false)} onAdd={(request) => void runMutation(() => add.mutateAsync(request))} />
    </Stack>;
  }

  const visibleFamilies = (families.data ?? []).filter((item) => `${item.name} ${item.description ?? ''}`.toLowerCase().includes(debouncedSearch.trim().toLowerCase()));
  return <Stack spacing={3}><PageHeader title="Patent Families" eyebrow="PATENT RECORDS" description="Browse internal patent family groupings and review their members." action={canEdit ? <Button variant="contained" startIcon={<Add />} onClick={() => { create.reset(); setCreateOpen(true); }}>Create family</Button> : undefined} />
    <Alert severity="info">Family membership does not imply identical status or dates across jurisdictions.</Alert>
    <SearchField value={search} onChange={setSearch} placeholder="Search families" fullWidth />
    {families.isLoading ? <LoadingState label="Loading patent families…" /> : families.isError ? <ErrorState title="Unable to load patent families" message={familyError(families.error)} action={<RetryButton onRetry={() => void families.refetch()} />} /> : visibleFamilies.length === 0 ? <EmptyState title={search ? 'No matching families' : 'No patent families yet'} description={search ? 'Try another search term.' : 'Create a family to group related patent records.'} /> : <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}><DataTable columns={[
      { key: 'name', header: 'Family', render: (row: PatentFamily) => <Typography fontWeight={600}>{row.name}</Typography> },
      { key: 'description', header: 'Description', render: (row: PatentFamily) => row.description || '—' },
      { key: 'created', header: 'Created', render: (row: PatentFamily) => new Date(row.createdAt).toLocaleDateString() },
      { key: 'actions', header: 'Actions', align: 'right', render: (row: PatentFamily) => <Button size="small" endIcon={<OpenInNew />} onClick={() => navigate(`/patent-families/${row.familyId}`)}>View members</Button> },
    ]} rows={visibleFamilies} getRowId={(row) => row.familyId} /></Paper>}
    <CreateFamilyDialog open={createOpen} busy={create.isPending} error={create.error} onClose={() => setCreateOpen(false)} onCreate={(name, description) => void runMutation(() => create.mutateAsync({ name, description: description || null }))} />
  </Stack>;
}
