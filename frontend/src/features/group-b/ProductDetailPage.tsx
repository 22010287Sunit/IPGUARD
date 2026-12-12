import { useState } from 'react';
import { ArchiveOutlined, ArrowBack, EditOutlined, LinkOutlined } from '@mui/icons-material';
import { Button, FormControlLabel, Paper, Stack, Switch, Typography } from '@mui/material';
import { useNavigate, useParams } from 'react-router-dom';
import { PageHeader } from '../../components/common/PageHeader';
import { DataTable, type DataColumn } from '../../components/common/DataTable';
import { StatusBadge } from '../../components/common/StatusBadge';
import { LoadingState } from '../../components/common/LoadingState';
import { EmptyState } from '../../components/common/EmptyState';
import { ConfirmationDialog } from '../../components/common/ConfirmationDialog';
import { DisclaimerBanner } from '../../components/common/DisclaimerBanner';
import { useAuth } from '../auth/AuthProvider';
import { AssociationFormDialog, type AssociationSavePayload } from './components/AssociationFormDialog';
import { GroupBMutationError, GroupBPagination, GroupBQueryError } from './components/GroupBCommon';
import { ProductFormDialog } from './components/ProductFormDialog';
import { canEditGroupB, useGroupBMutations, useProduct, useProductAssociations } from './hooks';
import type { Product, ProductPatentAssociation, ProductRequest } from './types';

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  return <Stack spacing={0.25} sx={{ minWidth: { xs: '100%', sm: 190 } }}>
    <Typography variant="caption" color="text.secondary">{label}</Typography>
    <Typography variant="body2">{value || '—'}</Typography>
  </Stack>;
}

export function ProductDetailPage() {
  const { id: rawId } = useParams();
  const id = Number(rawId);
  const navigate = useNavigate();
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [associationPage, setAssociationPage] = useState(0);
  const [associationSize, setAssociationSize] = useState(20);
  const [formOpen, setFormOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState<Product | null>(null);
  const [associationFormOpen, setAssociationFormOpen] = useState(false);
  const [editingAssociation, setEditingAssociation] = useState<ProductPatentAssociation | null>(null);
  const [archiveOpen, setArchiveOpen] = useState(false);
  const query = useProduct(id);
  const associations = useProductAssociations(id, associationPage, associationSize, includeArchived);
  const mutations = useGroupBMutations();

  const saveProduct = async (request: ProductRequest) => {
    await mutations.updateProduct.mutateAsync({ id, request });
    setFormOpen(false);
  };
  const saveAssociation = async (payload: AssociationSavePayload) => {
    if (payload.kind === 'create') await mutations.createAssociation.mutateAsync({ productId: payload.productId, request: payload.request });
    else await mutations.updateAssociation.mutateAsync({ id: payload.id, request: payload.request });
    setAssociationFormOpen(false);
  };
  const archive = async () => {
    try {
      await mutations.archiveProduct.mutateAsync(id);
      setArchiveOpen(false);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };

  if (!Number.isSafeInteger(id) || id < 1) return <GroupBQueryError error={new Error('The product ID is invalid.')} retry={() => navigate('/products')} />;
  if (query.isLoading) return <LoadingState label="Loading product…" />;
  if (query.isError || !query.data) return <GroupBQueryError error={query.error} retry={() => void query.refetch()} />;
  const product = query.data;

  const columns: DataColumn<ProductPatentAssociation>[] = [
    { key: 'patent', header: 'Patent', render: (row) => <Stack spacing={0.25}><Typography fontWeight={600}>{row.identifierDisplay}</Typography><Typography variant="caption" color="text.secondary">{row.jurisdictionCode} · {row.recordKind}</Typography></Stack> },
    { key: 'title', header: 'Title', render: (row) => row.patentTitle || '—' },
    { key: 'association', header: 'Association', render: (row) => row.associationType },
    { key: 'review', header: 'Review state', render: (row) => <StatusBadge label={row.reviewState} /> },
    { key: 'source', header: 'Source', render: (row) => row.sourceReference?.sourceName ?? '—' },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => canEdit ? <Button size="small" startIcon={<EditOutlined />} onClick={() => { setEditingAssociation(row); setAssociationFormOpen(true); }}>Edit</Button> : '—' },
  ];

  return (
    <Stack spacing={3}>
      <PageHeader title={product.name} description={`Product ${product.productCode}`} eyebrow="PRODUCT RECORD" action={<Stack direction="row" spacing={1}>
        <Button startIcon={<ArrowBack />} onClick={() => navigate('/products')}>Products</Button>
        {canEdit && <Button startIcon={<EditOutlined />} onClick={() => { setEditingProduct(product); mutations.updateProduct.reset(); setFormOpen(true); }}>Edit</Button>}
        {canEdit && product.status !== 'ARCHIVED' && <Button color="error" startIcon={<ArchiveOutlined />} onClick={() => { mutations.archiveProduct.reset(); setArchiveOpen(true); }}>Archive</Button>}
      </Stack>} />
      <GroupBMutationError error={mutations.archiveProduct.error} entity="product" />
      <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 3 }, borderRadius: 3 }}>
        <Stack spacing={2.5}>
          <Stack direction="row" alignItems="center" spacing={1.5}><Typography variant="h6">Product details</Typography><StatusBadge label={product.status} /></Stack>
          <Stack direction="row" useFlexGap flexWrap="wrap" gap={3}>
            <Field label="Product code" value={product.productCode} /><Field label="Name" value={product.name} />
            <Field label="Ingredient" value={product.ingredient} /><Field label="Strength" value={product.strength} />
            <Field label="Dosage form" value={product.dosageForm} /><Field label="Route" value={product.route} />
            <Field label="Development code" value={product.developmentCode} />
          </Stack>
        </Stack>
      </Paper>
      <Stack spacing={2}>
        <PageHeader title="Linked patents" description="Organizational associations only; they do not establish legal coverage." action={canEdit && product.status !== 'ARCHIVED' ? <Button variant="contained" startIcon={<LinkOutlined />} onClick={() => { setEditingAssociation(null); mutations.createAssociation.reset(); setAssociationFormOpen(true); }}>Add patent association</Button> : undefined} />
        <DisclaimerBanner />
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          <Stack direction="row" justifyContent="flex-end" sx={{ px: 2, pt: 1 }}>
            <FormControlLabel control={<Switch checked={includeArchived} onChange={(event) => { setAssociationPage(0); setIncludeArchived(event.target.checked); }} />} label="Include archived records" />
          </Stack>
          {associations.isLoading ? <LoadingState label="Loading linked patents…" /> : associations.isError ? <Stack p={2}><GroupBQueryError error={associations.error} retry={() => void associations.refetch()} /></Stack> : !associations.data ? <LoadingState label="Loading linked patents…" /> : associations.data.content.length === 0 ? <EmptyState title="No linked patents" description="Add an organizational association to connect a patent record to this product." /> : <DataTable columns={columns} rows={associations.data.content} getRowId={(row) => row.id} />}
          {associations.data && <GroupBPagination count={associations.data.totalElements} page={associationPage} rowsPerPage={associationSize} onPageChange={setAssociationPage} onRowsPerPageChange={(next) => { setAssociationSize(next); setAssociationPage(0); }} />}
        </Paper>
      </Stack>
      <ProductFormDialog open={formOpen} product={editingProduct} onClose={() => setFormOpen(false)} onSave={saveProduct} />
      <AssociationFormDialog open={associationFormOpen} productId={id} association={editingAssociation} onClose={() => setAssociationFormOpen(false)} onSave={saveAssociation} />
      <ConfirmationDialog open={archiveOpen} title="Archive product?" message={`Archive ${product.productCode} · ${product.name}? This action is one-way.`} confirmLabel="Archive product" onCancel={() => setArchiveOpen(false)} onConfirm={() => void archive()} busy={mutations.archiveProduct.isPending} />
    </Stack>
  );
}

