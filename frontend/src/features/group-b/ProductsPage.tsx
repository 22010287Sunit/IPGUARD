import { useEffect, useState } from 'react';
import { Add, ArchiveOutlined, OpenInNew, EditOutlined } from '@mui/icons-material';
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
import { ProductFormDialog } from './components/ProductFormDialog';
import { canEditGroupB, useDebouncedValue, useGroupBMutations, useProducts } from './hooks';
import type { Product, ProductRequest } from './types';

export function ProductsPage() {
  const navigate = useNavigate();
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Product | null>(null);
  const [archiveTarget, setArchiveTarget] = useState<Product | null>(null);
  const params = { page, size, search: debouncedSearch.trim(), includeArchived };
  const query = useProducts(params);
  const mutations = useGroupBMutations();

  useEffect(() => setPage(0), [debouncedSearch, includeArchived]);

  const openCreate = () => { setEditing(null); mutations.createProduct.reset(); setFormOpen(true); };
  const openEdit = (product: Product) => { setEditing(product); mutations.updateProduct.reset(); setFormOpen(true); };
  const save = async (request: ProductRequest) => {
    if (editing) await mutations.updateProduct.mutateAsync({ id: editing.id, request });
    else await mutations.createProduct.mutateAsync(request);
    setFormOpen(false);
  };
  const archive = async () => {
    if (!archiveTarget) return;
    try {
      await mutations.archiveProduct.mutateAsync(archiveTarget.id);
      setArchiveTarget(null);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };

  const columns: DataColumn<Product>[] = [
    { key: 'code', header: 'Product code', render: (row) => <Typography fontWeight={600}>{row.productCode}</Typography> },
    { key: 'name', header: 'Product', render: (row) => <Stack spacing={0.25}><Typography>{row.name}</Typography>{row.ingredient && <Typography variant="caption" color="text.secondary">{row.ingredient}</Typography>}</Stack> },
    { key: 'strength', header: 'Strength / form', render: (row) => [row.strength, row.dosageForm].filter(Boolean).join(' · ') || '—' },
    { key: 'status', header: 'Status', render: (row) => <StatusBadge label={row.status} /> },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => <Stack direction="row" justifyContent="flex-end" spacing={0.5}>
      <Button size="small" startIcon={<OpenInNew />} onClick={() => navigate(`/products/${row.id}`)}>View</Button>
      {canEdit && <Button size="small" startIcon={<EditOutlined />} onClick={() => openEdit(row)}>Edit</Button>}
      {canEdit && row.status !== 'ARCHIVED' && <Button size="small" color="error" startIcon={<ArchiveOutlined />} onClick={() => { mutations.archiveProduct.reset(); setArchiveTarget(row); }}>Archive</Button>}
    </Stack> },
  ];

  return (
    <Stack spacing={3}>
      <PageHeader title="Products" description="Maintain product records and review their linked patent associations." eyebrow="GROUP B · PRODUCT RECORDS" action={canEdit ? <Button variant="contained" startIcon={<Add />} onClick={openCreate}>Create product</Button> : undefined} />
      <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} alignItems={{ xs: 'stretch', md: 'center' }} spacing={2} justifyContent="space-between">
          <SearchField value={search} onChange={setSearch} placeholder="Search products" fullWidth />
          <FormControlLabel control={<Switch checked={includeArchived} onChange={(event) => setIncludeArchived(event.target.checked)} />} label="Include archived" />
        </Stack>
      </Paper>
      <GroupBMutationError error={mutations.archiveProduct.error} entity="product" />
      {query.isLoading ? <LoadingState label="Loading products…" /> : query.isError ? <GroupBQueryError error={query.error} retry={() => void query.refetch()} /> : !query.data ? <LoadingState label="Loading products…" /> : (
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          {query.data.content.length === 0 ? <EmptyState title="No products found" description={debouncedSearch ? 'Try a different search or clear the archived filter.' : 'Create a product to begin building the product register.'} /> : <DataTable columns={columns} rows={query.data.content} getRowId={(row) => row.id} />}
          <GroupBPagination count={query.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />
        </Paper>
      )}
      <ProductFormDialog open={formOpen} product={editing} onClose={() => setFormOpen(false)} onSave={save} />
      <ConfirmationDialog open={Boolean(archiveTarget)} title="Archive product?" message={archiveTarget ? `Archive ${archiveTarget.productCode} · ${archiveTarget.name}? This action is one-way.` : ''} confirmLabel="Archive product" onCancel={() => setArchiveTarget(null)} onConfirm={() => void archive()} busy={mutations.archiveProduct.isPending} />
    </Stack>
  );
}

