import { useEffect, useState } from 'react';
import { Add, ArchiveOutlined, EditOutlined, OpenInNew } from '@mui/icons-material';
import { Box, Button, FormControlLabel, MenuItem, Paper, Stack, Switch, Typography } from '@mui/material';
import { useNavigate } from 'react-router-dom';
import { PageHeader } from '../../components/common/PageHeader';
import { DataTable, type DataColumn } from '../../components/common/DataTable';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LoadingState } from '../../components/common/LoadingState';
import { EmptyState } from '../../components/common/EmptyState';
import { SearchField } from '../../components/common/SearchField';
import { ConfirmationDialog } from '../../components/common/ConfirmationDialog';
import { useAuth } from '../auth/AuthProvider';
import { GroupBMutationError, GroupBPagination, GroupBQueryError } from './components/GroupBCommon';
import { PatentFormDialog } from './components/PatentFormDialog';
import { JurisdictionSelect } from './components/JurisdictionSelect';
import { GroupBSelect } from './components/GroupBSelect';
import { canEditGroupB, useDebouncedValue, useGroupBMutations, useJurisdictions, usePatents } from './hooks';
import type { Patent } from './types';

export function PatentsPage() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [jurisdictionCode, setJurisdictionCode] = useState('');
  const debouncedJurisdiction = useDebouncedValue(jurisdictionCode);
  const [recordKind, setRecordKind] = useState('');
  const [includeArchived, setIncludeArchived] = useState(false);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Patent | null>(null);
  const [archiveTarget, setArchiveTarget] = useState<Patent | null>(null);
  const params = {
    page, size, search: debouncedSearch.trim(), jurisdictionCode: debouncedJurisdiction.trim(), recordKind, includeArchived,
  };
  const query = usePatents(params);
  const jurisdictionsQuery = useJurisdictions();
  const mutations = useGroupBMutations();

  useEffect(() => setPage(0), [debouncedSearch, debouncedJurisdiction, recordKind, includeArchived]);

  const openCreate = () => { setEditing(null); mutations.createPatent.reset(); setFormOpen(true); };
  const openEdit = (patent: Patent) => { setEditing(patent); mutations.updatePatent.reset(); setFormOpen(true); };
  const save = async (values: {
    jurisdictionCode: string; recordKind: 'APPLICATION' | 'GRANT'; identifierDisplay: string;
    title: string | null; applicant: string | null; owner: string | null; filingDate: string | null; publicationDate: string | null; grantDate: string | null;
  }) => {
    if (editing) {
      await mutations.updatePatent.mutateAsync({ id: editing.id, request: {
        title: values.title, applicant: values.applicant, owner: values.owner,
        filingDate: values.filingDate, publicationDate: values.publicationDate, grantDate: values.grantDate,
      } });
    } else {
      await mutations.createPatent.mutateAsync(values);
    }
    setFormOpen(false);
  };
  const archive = async () => {
    if (!archiveTarget) return;
    try {
      await mutations.archivePatent.mutateAsync(archiveTarget.id);
      setArchiveTarget(null);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };

  const columns: DataColumn<Patent>[] = [
    { key: 'identity', header: 'Patent identity', render: (row) => <Stack spacing={0.25}><Typography fontWeight={600}>{row.identifierDisplay}</Typography><Typography variant="caption" color="text.secondary">{row.jurisdictionCode} · {row.recordKind}</Typography></Stack> },
    { key: 'title', header: 'Title / owner', render: (row) => <Stack spacing={0.25}><Typography>{row.title || '—'}</Typography><Typography variant="caption" color="text.secondary">{row.owner || row.applicant || '—'}</Typography></Stack> },
    { key: 'dates', header: 'Filing / grant', render: (row) => `${row.filingDate ?? '—'} / ${row.grantDate ?? '—'}` },
    { key: 'status', header: 'Record status', render: (row) => <StatusBadge label={row.archived ? 'ARCHIVED' : 'ACTIVE'} /> },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => <Stack direction="row" justifyContent="flex-end" spacing={0.5}>
      <Button size="small" startIcon={<OpenInNew />} onClick={() => navigate(`/patents/${row.id}`)}>View</Button>
      {canEdit && <Button size="small" startIcon={<EditOutlined />} onClick={() => openEdit(row)}>Edit</Button>}
      {canEdit && !row.archived && <Button size="small" color="error" startIcon={<ArchiveOutlined />} onClick={() => { mutations.archivePatent.reset(); setArchiveTarget(row); }}>Archive</Button>}
    </Stack> },
  ];

  return (
    <Stack spacing={3}>
      <PageHeader title="Patents" description="Maintain patent records and review their current status and linked products." eyebrow="GROUP B · PATENT RECORDS" action={canEdit ? <Button variant="contained" startIcon={<Add />} onClick={openCreate}>Create patent</Button> : undefined} />
      <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
        <Stack spacing={2}>
          <Stack direction="row" spacing={2} useFlexGap flexWrap="wrap" alignItems="flex-start" sx={{ overflow: 'visible' }}>
            <Box sx={{ flex: '1 1 280px', minWidth: { xs: '100%', sm: 260 } }}>
              <SearchField value={search} onChange={setSearch} placeholder="Search patents" fullWidth />
            </Box>
            <JurisdictionSelect
              value={jurisdictionCode}
              jurisdictions={jurisdictionsQuery.data ?? []}
              loading={jurisdictionsQuery.isLoading}
              failed={jurisdictionsQuery.isError}
              includeAll
              width={180}
              onChange={(code) => setJurisdictionCode(code)}
              onRetry={() => void jurisdictionsQuery.refetch()}
            />
            <GroupBSelect
              label="Record kind"
              value={recordKind}
              onChange={setRecordKind}
              width={180}
              displayEmpty
              renderValue={(selected) => selected === 'APPLICATION' ? 'Application' : selected === 'GRANT' ? 'Grant' : 'All kinds'}
            >
              <MenuItem value="">All kinds</MenuItem>
              <MenuItem value="APPLICATION">Application</MenuItem>
              <MenuItem value="GRANT">Grant</MenuItem>
            </GroupBSelect>
          </Stack>
          <FormControlLabel sx={{ alignSelf: 'flex-end' }} control={<Switch checked={includeArchived} onChange={(event) => setIncludeArchived(event.target.checked)} />} label="Include archived" />
        </Stack>
      </Paper>
      <GroupBMutationError error={mutations.archivePatent.error} entity="patent" />
      {query.isLoading ? <LoadingState label="Loading patents…" /> : query.isError ? <GroupBQueryError error={query.error} retry={() => void query.refetch()} /> : !query.data ? <LoadingState label="Loading patents…" /> : (
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          {query.data.content.length === 0 ? <EmptyState title="No patents found" description={debouncedSearch || debouncedJurisdiction || recordKind ? 'Try changing the search or filters.' : 'Create a patent record to begin the register.'} /> : <DataTable columns={columns} rows={query.data.content} getRowId={(row) => row.id} />}
          <GroupBPagination count={query.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />
        </Paper>
      )}
      <PatentFormDialog open={formOpen} patent={editing} onClose={() => setFormOpen(false)} onSave={save} />
      <ConfirmationDialog open={Boolean(archiveTarget)} title="Archive patent?" message={archiveTarget ? `Archive ${archiveTarget.identifierDisplay}? This action is one-way.` : ''} confirmLabel="Archive patent" onCancel={() => setArchiveTarget(null)} onConfirm={() => void archive()} busy={mutations.archivePatent.isPending} />
    </Stack>
  );
}

