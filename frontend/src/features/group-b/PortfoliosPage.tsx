import { useEffect, useState } from 'react';
import { Add, ArchiveOutlined, OpenInNew } from '@mui/icons-material';
import { Button, FormControlLabel, Paper, Stack, Switch, Typography } from '@mui/material';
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
import { PortfolioFormDialog } from './components/PortfolioFormDialog';
import { canEditGroupB, useDebouncedValue, useGroupBMutations, usePortfolios } from './hooks';
import type { Portfolio } from './types';

export function PortfoliosPage() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [formOpen, setFormOpen] = useState(false);
  const [archiveTarget, setArchiveTarget] = useState<Portfolio | null>(null);
  const params = { page, size, search: debouncedSearch.trim(), includeArchived };
  const query = usePortfolios(params);
  const mutations = useGroupBMutations();

  useEffect(() => setPage(0), [debouncedSearch, includeArchived]);

  const create = async (request: { name: string; description: string | null }) => {
    await mutations.createPortfolio.mutateAsync(request);
    setFormOpen(false);
  };
  const archive = async () => {
    if (!archiveTarget) return;
    try {
      await mutations.archivePortfolio.mutateAsync(archiveTarget.id);
      setArchiveTarget(null);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };
  const columns: DataColumn<Portfolio>[] = [
    { key: 'name', header: 'Portfolio', render: (row) => <Stack spacing={0.25}><Typography fontWeight={600}>{row.name}</Typography>{row.description && <Typography variant="caption" color="text.secondary">{row.description}</Typography>}</Stack> },
    { key: 'products', header: 'Products', render: (row) => row.products.length },
    { key: 'patents', header: 'Patents', render: (row) => row.patents.length },
    { key: 'status', header: 'Status', render: (row) => <StatusBadge label={row.status} /> },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => <Stack direction="row" justifyContent="flex-end" spacing={0.5}>
      <Button size="small" startIcon={<OpenInNew />} onClick={() => navigate(`/portfolios/${row.id}`)}>View</Button>
      {canEdit && row.status !== 'ARCHIVED' && <Button size="small" color="error" startIcon={<ArchiveOutlined />} onClick={() => { mutations.archivePortfolio.reset(); setArchiveTarget(row); }}>Archive</Button>}
    </Stack> },
  ];

  return (
    <Stack spacing={3}>
      <PageHeader title="Portfolios" description="Group products and patent records for scoped portfolio work." eyebrow="GROUP B · PORTFOLIO ORGANIZATION" action={canEdit ? <Button variant="contained" startIcon={<Add />} onClick={() => { mutations.createPortfolio.reset(); setFormOpen(true); }}>Create portfolio</Button> : undefined} />
      <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} alignItems={{ xs: 'stretch', md: 'center' }} spacing={2} justifyContent="space-between">
          <SearchField value={search} onChange={setSearch} placeholder="Search portfolios" fullWidth />
          <FormControlLabel control={<Switch checked={includeArchived} onChange={(event) => setIncludeArchived(event.target.checked)} />} label="Include archived" />
        </Stack>
      </Paper>
      <GroupBMutationError error={mutations.archivePortfolio.error} entity="portfolio" />
      {query.isLoading ? <LoadingState label="Loading portfolios…" /> : query.isError ? <GroupBQueryError error={query.error} retry={() => void query.refetch()} /> : !query.data ? <LoadingState label="Loading portfolios…" /> : (
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          {query.data.content.length === 0 ? <EmptyState title="No portfolios found" description={debouncedSearch ? 'Try a different search or clear the archived filter.' : 'Create a portfolio to organize products and patent records.'} /> : <DataTable columns={columns} rows={query.data.content} getRowId={(row) => row.id} />}
          <GroupBPagination count={query.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />
        </Paper>
      )}
      <PortfolioFormDialog open={formOpen} onClose={() => setFormOpen(false)} onSave={create} />
      <ConfirmationDialog open={Boolean(archiveTarget)} title="Archive portfolio?" message={archiveTarget ? `Archive ${archiveTarget.name}? This action is one-way.` : ''} confirmLabel="Archive portfolio" onCancel={() => setArchiveTarget(null)} onConfirm={() => void archive()} busy={mutations.archivePortfolio.isPending} />
    </Stack>
  );
}

