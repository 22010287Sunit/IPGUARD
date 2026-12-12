import { useState } from 'react';
import { Add, ArchiveOutlined, ArrowBack, DeleteOutline } from '@mui/icons-material';
import { Button, Paper, Stack, Typography } from '@mui/material';
import { useNavigate, useParams } from 'react-router-dom';
import { PageHeader } from '../../components/common/PageHeader';
import { DataTable, type DataColumn } from '../../components/common/DataTable';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LoadingState } from '../../components/common/LoadingState';
import { EmptyState } from '../../components/common/EmptyState';
import { ConfirmationDialog } from '../../components/common/ConfirmationDialog';
import { useAuth } from '../auth/AuthProvider';
import { GroupBMutationError, GroupBQueryError } from './components/GroupBCommon';
import { PortfolioAssignmentDialog } from './components/PortfolioAssignmentDialog';
import { canEditGroupB, useGroupBMutations, usePortfolio } from './hooks';
import type { PatentSummary, ProductSummary } from './types';

type RemoveTarget = { kind: 'product' | 'patent'; id: number; label: string } | null;

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  return <Stack spacing={0.25} sx={{ minWidth: { xs: '100%', sm: 210 } }}>
    <Typography variant="caption" color="text.secondary">{label}</Typography>
    <Typography variant="body2">{value || '—'}</Typography>
  </Stack>;
}

export function PortfolioDetailPage() {
  const { id: rawId } = useParams();
  const id = Number(rawId);
  const navigate = useNavigate();
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const [assignmentKind, setAssignmentKind] = useState<'product' | 'patent' | null>(null);
  const [removeTarget, setRemoveTarget] = useState<RemoveTarget>(null);
  const [archiveOpen, setArchiveOpen] = useState(false);
  const query = usePortfolio(id);
  const mutations = useGroupBMutations();

  const assign = async (recordId: number) => {
    if (assignmentKind === 'product') await mutations.assignProduct.mutateAsync({ portfolioId: id, productId: recordId });
    if (assignmentKind === 'patent') await mutations.assignPatent.mutateAsync({ portfolioId: id, patentId: recordId });
    setAssignmentKind(null);
  };
  const remove = async () => {
    if (!removeTarget) return;
    try {
      if (removeTarget.kind === 'product') await mutations.removeProduct.mutateAsync({ portfolioId: id, productId: removeTarget.id });
      else await mutations.removePatent.mutateAsync({ portfolioId: id, patentId: removeTarget.id });
      setRemoveTarget(null);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };
  const archive = async () => {
    try {
      await mutations.archivePortfolio.mutateAsync(id);
      setArchiveOpen(false);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };

  if (!Number.isSafeInteger(id) || id < 1) return <GroupBQueryError error={new Error('The portfolio ID is invalid.')} retry={() => navigate('/portfolios')} />;
  if (query.isLoading) return <LoadingState label="Loading portfolio…" />;
  if (query.isError || !query.data) return <GroupBQueryError error={query.error} retry={() => void query.refetch()} />;
  const portfolio = query.data;

  const productColumns: DataColumn<ProductSummary>[] = [
    { key: 'code', header: 'Product code', render: (row) => <Typography fontWeight={600}>{row.productCode}</Typography> },
    { key: 'name', header: 'Product', render: (row) => row.name },
    { key: 'status', header: 'Status', render: (row) => <StatusBadge label={row.status} /> },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => <Stack direction="row" spacing={0.5} justifyContent="flex-end">
      <Button size="small" onClick={() => navigate(`/products/${row.id}`)}>View</Button>
      {canEdit && <Button size="small" color="error" startIcon={<DeleteOutline />} onClick={() => { mutations.removeProduct.reset(); setRemoveTarget({ kind: 'product', id: row.id, label: `${row.productCode} · ${row.name}` }); }}>Remove</Button>}
    </Stack> },
  ];
  const patentColumns: DataColumn<PatentSummary>[] = [
    { key: 'identity', header: 'Patent identity', render: (row) => <Stack spacing={0.25}><Typography fontWeight={600}>{row.identifierDisplay}</Typography><Typography variant="caption" color="text.secondary">{row.jurisdictionCode} · {row.recordKind}</Typography></Stack> },
    { key: 'title', header: 'Title', render: (row) => row.title || '—' },
    { key: 'status', header: 'Status', render: (row) => <StatusBadge label={row.archived ? 'ARCHIVED' : 'ACTIVE'} /> },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => <Stack direction="row" spacing={0.5} justifyContent="flex-end">
      <Button size="small" onClick={() => navigate(`/patents/${row.id}`)}>View</Button>
      {canEdit && <Button size="small" color="error" startIcon={<DeleteOutline />} onClick={() => { mutations.removePatent.reset(); setRemoveTarget({ kind: 'patent', id: row.id, label: `${row.jurisdictionCode} · ${row.recordKind} · ${row.identifierDisplay}` }); }}>Remove</Button>}
    </Stack> },
  ];

  return (
    <Stack spacing={3}>
      <PageHeader title={portfolio.name} description={portfolio.description || 'Portfolio record and assigned products and patents.'} eyebrow="PORTFOLIO" action={<Stack direction="row" spacing={1}>
        <Button startIcon={<ArrowBack />} onClick={() => navigate('/portfolios')}>Portfolios</Button>
        {canEdit && portfolio.status !== 'ARCHIVED' && <Button color="error" startIcon={<ArchiveOutlined />} onClick={() => { mutations.archivePortfolio.reset(); setArchiveOpen(true); }}>Archive</Button>}
      </Stack>} />
      <GroupBMutationError error={mutations.archivePortfolio.error ?? mutations.removeProduct.error ?? mutations.removePatent.error} />
      <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 3 }, borderRadius: 3 }}>
        <Stack spacing={2.5}>
          <Stack direction="row" alignItems="center" spacing={1.5}><Typography variant="h6">Portfolio details</Typography><StatusBadge label={portfolio.status} /></Stack>
          <Stack direction="row" useFlexGap flexWrap="wrap" gap={3}>
            <Field label="Portfolio name" value={portfolio.name} /><Field label="Description" value={portfolio.description} />
            <Field label="Products" value={String(portfolio.products.length)} /><Field label="Patents" value={String(portfolio.patents.length)} />
          </Stack>
        </Stack>
      </Paper>
      <Stack spacing={2}>
        <PageHeader title="Assigned products" description="Products currently linked to this portfolio." action={canEdit && portfolio.status !== 'ARCHIVED' ? <Button variant="contained" startIcon={<Add />} onClick={() => { mutations.assignProduct.reset(); setAssignmentKind('product'); }}>Add product</Button> : undefined} />
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          {portfolio.products.length === 0 ? <EmptyState title="No products assigned" description="Search existing products to add one to this portfolio." /> : <DataTable columns={productColumns} rows={portfolio.products} getRowId={(row) => row.id} />}
        </Paper>
      </Stack>
      <Stack spacing={2}>
        <PageHeader title="Assigned patents" description="Patent records currently linked to this portfolio." action={canEdit && portfolio.status !== 'ARCHIVED' ? <Button variant="contained" startIcon={<Add />} onClick={() => { mutations.assignPatent.reset(); setAssignmentKind('patent'); }}>Add patent</Button> : undefined} />
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          {portfolio.patents.length === 0 ? <EmptyState title="No patents assigned" description="Search existing patent records to add one to this portfolio." /> : <DataTable columns={patentColumns} rows={portfolio.patents} getRowId={(row) => row.id} />}
        </Paper>
      </Stack>
      <PortfolioAssignmentDialog
        open={assignmentKind !== null}
        kind={assignmentKind ?? 'product'}
        existingIds={assignmentKind === 'patent' ? portfolio.patents.map((row) => row.id) : portfolio.products.map((row) => row.id)}
        onClose={() => setAssignmentKind(null)}
        onAssign={assign}
      />
      <ConfirmationDialog open={Boolean(removeTarget)} title={`Remove ${removeTarget?.kind ?? 'record'}?`} message={removeTarget ? `Remove ${removeTarget.label} from ${portfolio.name}?` : ''} confirmLabel="Remove" onCancel={() => setRemoveTarget(null)} onConfirm={() => void remove()} busy={mutations.removeProduct.isPending || mutations.removePatent.isPending} />
      <ConfirmationDialog open={archiveOpen} title="Archive portfolio?" message={`Archive ${portfolio.name}? This action is one-way.`} confirmLabel="Archive portfolio" onCancel={() => setArchiveOpen(false)} onConfirm={() => void archive()} busy={mutations.archivePortfolio.isPending} />
    </Stack>
  );
}

