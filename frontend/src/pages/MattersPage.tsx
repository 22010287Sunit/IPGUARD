import { useEffect, useState } from 'react';
import { useInfiniteQuery, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Button, FormControl, FormHelperText, InputLabel, MenuItem, Paper, Select, Stack, Tab, Tabs, TablePagination, TextField, Typography } from '@mui/material';
import { Link as RouterLink, useSearchParams } from 'react-router-dom';
import { getApiErrorMessage } from '../api/apiErrors';
import { ApiRequestError, isUnavailableOrForbidden, UNAVAILABLE_MESSAGE } from '../components/common/ApiRequestState';
import { DataTable, type DataColumn } from '../components/common/DataTable';
import { DisclaimerBanner } from '../components/common/DisclaimerBanner';
import { EmptyState } from '../components/common/EmptyState';
import { FormDialog } from '../components/common/FormDialog';
import { LoadingState } from '../components/common/LoadingState';
import { PageHeader } from '../components/common/PageHeader';
import { StatusBadge } from '../components/common/StatusBadge';
import { ConfirmationDialog } from '../components/common/ConfirmationDialog';
import { useAuth } from '../features/auth/AuthProvider';
import { groupBApi } from '../features/group-b/api';
import { DeadlinesPanel, TasksPanel } from '../features/matters/WorkPanels';
import { matterApi, type Matter, type MatterFilters, type MatterRequest } from '../features/matters/api';

function parseId(value: string): number | null | undefined {
  if (!value.trim()) return null;
  const parsed = Number(value);
  return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : undefined;
}

function MatterFormDialog({ open, matter, onClose, onSave }: { open: boolean; matter: Matter | null; onClose: () => void; onSave: (request: MatterRequest) => Promise<void> }) {
  const jurisdictions = useQuery({ queryKey: ['jurisdictions'], queryFn: () => groupBApi.jurisdictions(), enabled: open, staleTime: 300000 });
  const ownerOptionsQuery = useInfiniteQuery({
    queryKey: ['matter-owner-options'],
    queryFn: ({ pageParam }) => matterApi.ownerOptions(pageParam),
    initialPageParam: 0,
    getNextPageParam: (lastPage) => lastPage.pageNumber + 1 < lastPage.totalPages ? lastPage.pageNumber + 1 : undefined,
    enabled: open,
  });
  const [number, setNumber] = useState(''); const [title, setTitle] = useState(''); const [type, setType] = useState('LITIGATION');
  const [jurisdictionId, setJurisdictionId] = useState(''); const [ownerUserId, setOwnerUserId] = useState(''); const [classification, setClassification] = useState('INTERNAL'); const [openedOn, setOpenedOn] = useState('');
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  const owners = ownerOptionsQuery.data?.pages.flatMap((page) => page.content) ?? [];
  const totalOwners = ownerOptionsQuery.data?.pages[0]?.totalElements ?? 0;
  useEffect(() => {
    if (open) {
      setNumber(matter?.matterNumber ?? ''); setTitle(matter?.title ?? ''); setType(matter?.matterType ?? 'LITIGATION');
      setJurisdictionId(matter?.jurisdictionId ? String(matter.jurisdictionId) : ''); setOwnerUserId(matter?.ownerUserId ? String(matter.ownerUserId) : '');
      setClassification(matter?.confidentialityClassification ?? 'INTERNAL'); setOpenedOn(matter?.openedOn ?? ''); setError('');
    }
  }, [open, matter]);
  useEffect(() => {
    if (!open || !matter || !ownerUserId || ownerOptionsQuery.isLoading || ownerOptionsQuery.isError || ownerOptionsQuery.isFetchingNextPage) return;
    if (!owners.some((owner) => owner.userId === Number(ownerUserId)) && ownerOptionsQuery.hasNextPage) {
      void ownerOptionsQuery.fetchNextPage();
    }
  }, [open, matter, ownerUserId, owners, ownerOptionsQuery.isLoading, ownerOptionsQuery.isError,
    ownerOptionsQuery.isFetchingNextPage, ownerOptionsQuery.hasNextPage, ownerOptionsQuery.fetchNextPage]);
  async function submit() {
    const jurisdiction = parseId(jurisdictionId); const owner = parseId(ownerUserId);
    if (!number.trim() || !title.trim() || !type.trim() || !classification.trim() || !openedOn || jurisdiction === undefined) {
      setError('Enter a matter number, title, type, confidentiality classification and opened date. Use valid positive IDs.'); return;
    }
    if (owner === null || owner === undefined || !owners.some((option) => option.userId === owner)) {
      setError('Select an active user as the matter owner.'); return;
    }
    setBusy(true); setError('');
    try { await onSave({ matterNumber: number.trim(), title: title.trim(), matterType: type.trim(), jurisdictionId: jurisdiction, ownerUserId: owner, confidentialityClassification: classification.trim(), openedOn }); }
    catch (cause) { setError(isUnavailableOrForbidden(cause) ? UNAVAILABLE_MESSAGE : getApiErrorMessage(cause)); } finally { setBusy(false); }
  }
  return <FormDialog open={open} title={matter ? 'Edit matter' : 'Create matter'} submitLabel={matter ? 'Save matter' : 'Create matter'} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
    <Stack spacing={2} sx={{ pt: 1 }}>
      {error && <Alert severity="error" role="alert">{error}</Alert>}
      <TextField label="Matter number" value={number} onChange={(event) => setNumber(event.target.value)} required inputProps={{ maxLength: 100 }} />
      <TextField label="Matter title" value={title} onChange={(event) => setTitle(event.target.value)} required inputProps={{ maxLength: 300 }} />
      <FormControl required><InputLabel id="matter-type-label">Matter type</InputLabel><Select labelId="matter-type-label" label="Matter type" value={type} onChange={(event) => setType(event.target.value)}>{['LITIGATION', 'OPPOSITION', 'PARAGRAPH_IV', 'OFFICE_ACTION', 'OTHER'].map((item) => <MenuItem key={item} value={item}>{item.replaceAll('_', ' ')}</MenuItem>)}</Select></FormControl>
      {jurisdictions.isError ? <ApiRequestError error={jurisdictions.error} retry={() => void jurisdictions.refetch()} message="Jurisdictions could not be loaded." /> : <FormControl>
        <InputLabel id="matter-jurisdiction-label">Jurisdiction (optional)</InputLabel>
        <Select labelId="matter-jurisdiction-label" label="Jurisdiction (optional)" value={jurisdictionId} onChange={(event) => setJurisdictionId(event.target.value)}>
          <MenuItem value="">No jurisdiction</MenuItem>{(jurisdictions.data ?? []).map((item) => <MenuItem key={item.id} value={String(item.id)}>{item.code} · {item.name}</MenuItem>)}
        </Select>
      </FormControl>}
      <FormControl required fullWidth disabled={ownerOptionsQuery.isLoading || owners.length === 0} error={Boolean(ownerOptionsQuery.isError)}>
        <InputLabel id="matter-owner-label">Matter owner</InputLabel>
        <Select labelId="matter-owner-label" label="Matter owner" value={ownerUserId} onChange={(event) => setOwnerUserId(event.target.value)}>
          {owners.length === 0 && <MenuItem value="" disabled>{ownerOptionsQuery.isLoading ? 'Loading active users…' : 'No active users available'}</MenuItem>}
          {owners.map((owner) => <MenuItem key={owner.userId} value={String(owner.userId)}>{owner.displayName}</MenuItem>)}
        </Select>
        <FormHelperText>{ownerOptionsQuery.isLoading ? 'Loading active users…' : totalOwners > 0 ? `${owners.length} of ${totalOwners} active users loaded` : 'Select an active user to own this matter.'}</FormHelperText>
      </FormControl>
      {ownerOptionsQuery.isError && <ApiRequestError error={ownerOptionsQuery.error} retry={() => {
        if (ownerOptionsQuery.data && ownerOptionsQuery.hasNextPage) void ownerOptionsQuery.fetchNextPage();
        else void ownerOptionsQuery.refetch();
      }} message="Eligible matter owners could not be loaded." />}
      {ownerOptionsQuery.hasNextPage && <Button size="small" onClick={() => void ownerOptionsQuery.fetchNextPage()} disabled={ownerOptionsQuery.isFetchingNextPage}>
        {ownerOptionsQuery.isFetchingNextPage ? 'Loading more owners…' : 'Load more owners'}
      </Button>}
      <TextField label="Confidentiality classification" value={classification} onChange={(event) => setClassification(event.target.value)} required />
      <TextField label="Opened on" type="date" value={openedOn} onChange={(event) => setOpenedOn(event.target.value)} required InputLabelProps={{ shrink: true }} />
    </Stack>
  </FormDialog>;
}

function MatterDetails({ id, canEdit, canVerify }: { id: number; canEdit: boolean; canVerify: boolean }) {
  const client = useQueryClient(); const [tab, setTab] = useState('overview'); const [editing, setEditing] = useState(false); const [error, setError] = useState('');
  const [, setSearchParams] = useSearchParams();
  const [transition, setTransition] = useState<{ matter: Matter; status: string } | null>(null);
  const matter = useQuery({ queryKey: ['matter', id], queryFn: () => matterApi.matter(id) });
  const products = useQuery({ queryKey: ['matter', id, 'products'], queryFn: () => matterApi.products(id), enabled: tab === 'linked' });
  const patents = useQuery({ queryKey: ['matter', id, 'patents'], queryFn: () => matterApi.patents(id), enabled: tab === 'linked' });
  const protections = useQuery({ queryKey: ['matter', id, 'protections'], queryFn: () => matterApi.protections(id), enabled: tab === 'linked' });
  const [linkType, setLinkType] = useState('product'); const [linkedId, setLinkedId] = useState(''); const [relationshipNote, setRelationshipNote] = useState('');
  if (matter.isLoading) return <LoadingState label="Loading matter…" />;
  if (matter.isError) return <ApiRequestError error={matter.error} retry={() => void matter.refetch()} message="Matter details could not be loaded." />;
  if (!matter.data) return <LoadingState label="Loading matter…" />;
  const current = matter.data;
  const transitions: Record<string, string[]> = { OPEN: ['ON_HOLD', 'CLOSED'], ON_HOLD: ['OPEN', 'CLOSED'] };
  async function save(request: MatterRequest) {
    await matterApi.updateMatter(id, request); setEditing(false); await client.invalidateQueries({ queryKey: ['matter', id] }); await client.invalidateQueries({ queryKey: ['matters'] });
  }
  async function changeStatus(status: string) {
    if (status === 'CLOSED') { setTransition({ matter: current, status }); return; }
    try { await matterApi.transitionMatter(id, status); await client.invalidateQueries({ queryKey: ['matter', id] }); await client.invalidateQueries({ queryKey: ['matters'] }); } catch (cause) { setError(isUnavailableOrForbidden(cause) ? UNAVAILABLE_MESSAGE : getApiErrorMessage(cause)); }
  }
  async function confirmStatus() {
    if (!transition) return;
    try { await matterApi.transitionMatter(id, transition.status); setTransition(null); await client.invalidateQueries({ queryKey: ['matter', id] }); await client.invalidateQueries({ queryKey: ['matters'] }); } catch (cause) { setError(isUnavailableOrForbidden(cause) ? UNAVAILABLE_MESSAGE : getApiErrorMessage(cause)); }
  }
  async function linkRecord() {
    const targetId = parseId(linkedId);
    if (!targetId || targetId === undefined) { setError('Enter a valid positive record ID.'); return; }
    setError('');
    try {
      if (linkType === 'product') await matterApi.linkProduct(id, targetId, relationshipNote.trim());
      else if (linkType === 'patent') await matterApi.linkPatent(id, targetId, relationshipNote.trim());
      else await matterApi.linkProtection(id, targetId, relationshipNote.trim());
      setLinkedId(''); setRelationshipNote('');
      await client.invalidateQueries({ queryKey: ['matter', id, linkType === 'product' ? 'products' : linkType === 'patent' ? 'patents' : 'protections'] });
    } catch (cause) { setError(isUnavailableOrForbidden(cause) ? UNAVAILABLE_MESSAGE : getApiErrorMessage(cause)); }
  }
  return <Stack spacing={2}>
    <PageHeader title={current.title} description={`Matter ${current.matterNumber}`} eyebrow="MATTER DETAIL" action={<Stack direction="row" spacing={1} flexWrap="wrap"><Button onClick={() => setSearchParams({})}>Back to matters</Button><StatusBadge label={current.status} />{canEdit && <Button onClick={() => setEditing(true)}>Edit</Button>}{canEdit && (transitions[current.status] ?? []).map((status) => <Button key={status} onClick={() => void changeStatus(status)}>{status.replaceAll('_', ' ')}</Button>)}</Stack>} />
    {error && <Alert severity="error" role="alert">{error}</Alert>}
    <Paper variant="outlined" sx={{ borderRadius: 3 }}>
      <Tabs value={tab} onChange={(_event, value) => setTab(value)} aria-label="Matter detail sections" variant="scrollable" allowScrollButtonsMobile>
        <Tab value="overview" label="Overview" /><Tab value="tasks" label="Tasks" /><Tab value="deadlines" label="Deadlines" /><Tab value="linked" label="Linked records" />
      </Tabs>
      <Stack p={2.5} spacing={2}>
        {tab === 'overview' && <Stack direction="row" useFlexGap flexWrap="wrap" gap={3}>
          <Stack><Typography variant="caption" color="text.secondary">Matter type</Typography><Typography>{current.matterType}</Typography></Stack>
          <Stack><Typography variant="caption" color="text.secondary">Owner user ID</Typography><Typography>{current.ownerUserId}</Typography></Stack>
          <Stack><Typography variant="caption" color="text.secondary">Jurisdiction ID</Typography><Typography>{current.jurisdictionId ?? '—'}</Typography></Stack>
          <Stack><Typography variant="caption" color="text.secondary">Confidentiality</Typography><Typography>{current.confidentialityClassification}</Typography></Stack>
          <Stack><Typography variant="caption" color="text.secondary">Opened on</Typography><Typography>{current.openedOn}</Typography></Stack>
          <Stack><Typography variant="caption" color="text.secondary">Closed on</Typography><Typography>{current.closedOn ?? '—'}</Typography></Stack>
          <Stack><Typography variant="caption" color="text.secondary">Created at (UTC)</Typography><Typography>{current.createdAt} UTC</Typography></Stack>
        </Stack>}
        {tab === 'tasks' && <TasksPanel matterId={id} canEdit={canEdit} />}
        {tab === 'deadlines' && <DeadlinesPanel matterId={id} canEdit={canEdit} canVerify={canVerify} />}
        {tab === 'linked' && <Stack spacing={2}>
          {canEdit && <Stack direction={{ xs: 'column', md: 'row' }} spacing={1} alignItems={{ md: 'center' }}>
            <FormControl sx={{ minWidth: 170 }}><InputLabel id="link-type-label">Record type</InputLabel><Select labelId="link-type-label" label="Record type" value={linkType} onChange={(event) => setLinkType(event.target.value)}><MenuItem value="product">Product</MenuItem><MenuItem value="patent">Patent</MenuItem><MenuItem value="protection">Protection record</MenuItem></Select></FormControl>
            <TextField label="Record ID" type="number" value={linkedId} onChange={(event) => setLinkedId(event.target.value)} />
            <TextField label="Relationship note (optional)" value={relationshipNote} onChange={(event) => setRelationshipNote(event.target.value)} />
            <Button variant="contained" onClick={() => void linkRecord()}>Link record</Button>
          </Stack>}
          {products.isError ? <ApiRequestError error={products.error} retry={() => void products.refetch()} message="Linked products could not be loaded." /> : products.isLoading ? <LoadingState label="Loading linked products…" /> : <Stack spacing={0.5}><Typography variant="subtitle2">Operational product associations</Typography><DisclaimerBanner />{products.data?.length ? products.data.map((item) => <Typography key={item.productId}><Button component={RouterLink} to={`/products/${item.productId}`} size="small">{item.productCode} · {item.name}</Button> · {item.relationshipNote || 'Operational association'}</Typography>) : <Typography color="text.secondary">No linked products.</Typography>}</Stack>}
          {patents.isError ? <ApiRequestError error={patents.error} retry={() => void patents.refetch()} message="Linked patents could not be loaded." /> : patents.isLoading ? <LoadingState label="Loading linked patents…" /> : <Stack spacing={0.5}><Typography variant="subtitle2">Patents</Typography>{patents.data?.length ? patents.data.map((item) => <Typography key={item.patentId}><Button component={RouterLink} to={`/patents/${item.patentId}`} size="small">{item.identifierDisplay} · {item.jurisdictionCode}</Button> · {item.title || '—'}</Typography>) : <Typography color="text.secondary">No linked patents.</Typography>}</Stack>}
          {protections.isError ? <ApiRequestError error={protections.error} retry={() => void protections.refetch()} message="Linked protection records could not be loaded." /> : protections.isLoading ? <LoadingState label="Loading linked protection records…" /> : <Stack spacing={0.5}><Typography variant="subtitle2">Protection records</Typography>{protections.data?.length ? <><DisclaimerBanner />{protections.data.map((item) => <Typography key={item.protectionRecordId}><Button component={RouterLink} to={`/protection-timeline?recordId=${item.protectionRecordId}`} size="small">{item.title || item.externalIdentifier || `Protection record ${item.protectionRecordId}`}</Button> · {item.relationshipNote || 'Operational association'}</Typography>)}</> : <Typography color="text.secondary">No linked protection records.</Typography>}</Stack>}
        </Stack>}
      </Stack>
    </Paper>
    <MatterFormDialog open={editing} matter={editing ? current : null} onClose={() => setEditing(false)} onSave={save} />
    <ConfirmationDialog open={Boolean(transition)} title="Close matter?" message="Closing this matter is a terminal transition. Confirm to continue." confirmLabel="Close matter" onCancel={() => setTransition(null)} onConfirm={() => void confirmStatus()} />
  </Stack>;
}

export function MattersPage() {
  const { user } = useAuth(); const canCreateMatter = Boolean(user?.permissions.includes('CREATE_EDIT')); const canVerify = Boolean(user?.permissions.includes('VERIFY'));
  const [searchParams, setSearchParams] = useSearchParams(); const id = Number(searchParams.get('matterId'));
  const selectedId = Number.isSafeInteger(id) && id > 0 ? id : 0;
  const [filters, setFilters] = useState<MatterFilters>({ page: 0, size: 20, status: '', type: '', owner: '' });
  const [createOpen, setCreateOpen] = useState(false); const client = useQueryClient();
  const list = useQuery({ queryKey: ['matters', filters], queryFn: () => matterApi.matters(filters) });
  const columns: DataColumn<Matter>[] = [
    { key: 'number', header: 'Matter', render: (matter) => <Stack><Button size="small" sx={{ justifyContent: 'flex-start' }} onClick={() => setSearchParams({ matterId: String(matter.id) })}>{matter.matterNumber}</Button><Typography variant="caption">{matter.title}</Typography></Stack> },
    { key: 'type', header: 'Type', render: (matter) => matter.matterType },
    { key: 'status', header: 'Status', render: (matter) => <StatusBadge label={matter.status} /> },
    { key: 'owner', header: 'Owner user ID', render: (matter) => matter.ownerUserId },
    { key: 'date', header: 'Opened on', render: (matter) => matter.openedOn },
  ];
  async function create(request: MatterRequest) {
    await matterApi.createMatter(request); setCreateOpen(false); await client.invalidateQueries({ queryKey: ['matters'] });
  }

  return <Stack spacing={3}>
    <PageHeader title="Legal Matters" description="Coordinate authorized matters, tasks, deadlines and linked records." eyebrow="MATTERS" action={canCreateMatter ? <Button variant="contained" onClick={() => setCreateOpen(true)}>Create matter</Button> : undefined} />
    <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
        <FormControl sx={{ minWidth: 170 }}><InputLabel id="matter-status-label">Status</InputLabel><Select labelId="matter-status-label" label="Status" value={filters.status} onChange={(event) => setFilters((current) => ({ ...current, page: 0, status: event.target.value }))}><MenuItem value="">All statuses</MenuItem>{['OPEN', 'ON_HOLD', 'CLOSED'].map((status) => <MenuItem key={status} value={status}>{status.replaceAll('_', ' ')}</MenuItem>)}</Select></FormControl>
        <TextField label="Matter type" value={filters.type} onChange={(event) => setFilters((current) => ({ ...current, page: 0, type: event.target.value }))} />
        <TextField label="Owner user ID" type="number" value={filters.owner} onChange={(event) => setFilters((current) => ({ ...current, page: 0, owner: event.target.value }))} />
      </Stack>
    </Paper>
    {list.isLoading ? <LoadingState label="Loading matters…" /> : list.isError ? <ApiRequestError error={list.error} retry={() => void list.refetch()} message="Matters could not be loaded." /> : !list.data ? <LoadingState label="Loading matters…" /> : list.data.content.length === 0 ? <EmptyState title="No matters found" description="Try changing the filters or create a matter if you have permission." /> : <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}><DataTable columns={columns} rows={list.data.content} getRowId={(matter) => matter.id} /><TablePagination component="div" count={list.data.totalElements} page={filters.page} rowsPerPage={filters.size} onPageChange={(_event, page) => setFilters((current) => ({ ...current, page }))} onRowsPerPageChange={(event) => setFilters((current) => ({ ...current, page: 0, size: Number(event.target.value) }))} rowsPerPageOptions={[10, 20, 50]} /></Paper>}
    {selectedId > 0 && <MatterDetails key={selectedId} id={selectedId} canEdit canVerify={canVerify} />}
    {selectedId === 0 && searchParams.has('matterId') && <Alert severity="info" role="status">{UNAVAILABLE_MESSAGE}</Alert>}
    <MatterFormDialog open={createOpen} matter={null} onClose={() => setCreateOpen(false)} onSave={async (request) => { try { await create(request); } catch (cause) { throw cause; } }} />
  </Stack>;
}
