import { useState } from 'react';
import { Add, ArchiveOutlined, ArrowBack, EditOutlined, LinkOutlined } from '@mui/icons-material';
import { Alert, Button, FormControlLabel, Paper, Stack, Switch, Typography } from '@mui/material';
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
import { PatentFormDialog } from './components/PatentFormDialog';
import { canEditGroupB, useCurrentPatentStatus, useGroupBMutations, usePatent, usePatentAssociations } from './hooks';
import type { Patent, ProductPatentAssociation } from './types';

function Field({ label, value }: { label: string; value: string | null | undefined }) {
  return <Stack spacing={0.25} sx={{ minWidth: { xs: '100%', sm: 190 } }}>
    <Typography variant="caption" color="text.secondary">{label}</Typography>
    <Typography variant="body2">{value || '—'}</Typography>
  </Stack>;
}

export function PatentDetailPage() {
  const { id: rawId } = useParams();
  const id = Number(rawId);
  const navigate = useNavigate();
  const { user } = useAuth();
  const canEdit = canEditGroupB(user?.roles ?? []);
  const [includeArchived, setIncludeArchived] = useState(false);
  const [associationPage, setAssociationPage] = useState(0);
  const [associationSize, setAssociationSize] = useState(20);
  const [formOpen, setFormOpen] = useState(false);
  const [associationFormOpen, setAssociationFormOpen] = useState(false);
  const [editingAssociation, setEditingAssociation] = useState<ProductPatentAssociation | null>(null);
  const [archiveOpen, setArchiveOpen] = useState(false);
  const query = usePatent(id);
  const currentStatus = useCurrentPatentStatus(id);
  const associations = usePatentAssociations(id, associationPage, associationSize, includeArchived);
  const mutations = useGroupBMutations();

  const savePatent = async (values: {
    jurisdictionCode: string; recordKind: 'APPLICATION' | 'GRANT'; identifierDisplay: string;
    title: string | null; applicant: string | null; owner: string | null; filingDate: string | null; publicationDate: string | null; grantDate: string | null;
  }) => {
    await mutations.updatePatent.mutateAsync({ id, request: {
      title: values.title, applicant: values.applicant, owner: values.owner,
      filingDate: values.filingDate, publicationDate: values.publicationDate, grantDate: values.grantDate,
    } });
    setFormOpen(false);
  };
  const saveAssociation = async (payload: AssociationSavePayload) => {
    if (payload.kind === 'create') await mutations.createAssociation.mutateAsync({ productId: payload.productId, request: payload.request });
    else await mutations.updateAssociation.mutateAsync({ id: payload.id, request: payload.request });
    setAssociationFormOpen(false);
  };
  const archive = async () => {
    try {
      await mutations.archivePatent.mutateAsync(id);
      setArchiveOpen(false);
    } catch {
      // The mutation error is rendered inline; keep the confirmation open.
    }
  };

  if (!Number.isSafeInteger(id) || id < 1) return <GroupBQueryError error={new Error('The patent ID is invalid.')} retry={() => navigate('/patents')} />;
  if (query.isLoading) return <LoadingState label="Loading patent…" />;
  if (query.isError || !query.data) return <GroupBQueryError error={query.error} retry={() => void query.refetch()} />;
  const patent = query.data;

  const columns: DataColumn<ProductPatentAssociation>[] = [
    { key: 'product', header: 'Linked product', render: (row) => <Stack spacing={0.25}><Typography fontWeight={600}>{row.productCode}</Typography><Typography variant="caption" color="text.secondary">{row.productName}</Typography></Stack> },
    { key: 'association', header: 'Association', render: (row) => row.associationType },
    { key: 'review', header: 'Review state', render: (row) => <StatusBadge label={row.reviewState} /> },
    { key: 'source', header: 'Source', render: (row) => row.sourceReference?.sourceName ?? '—' },
    { key: 'actions', header: 'Actions', align: 'right', render: (row) => canEdit ? <Button size="small" startIcon={<EditOutlined />} onClick={() => { setEditingAssociation(row); setAssociationFormOpen(true); }}>Edit</Button> : '—' },
  ];

  return (
    <Stack spacing={3}>
      <PageHeader title={patent.identifierDisplay} description={patent.title || 'Patent record'} eyebrow="PATENT RECORD" action={<Stack direction="row" spacing={1}>
        <Button startIcon={<ArrowBack />} onClick={() => navigate('/patents')}>Patents</Button>
        {canEdit && <Button startIcon={<EditOutlined />} onClick={() => { mutations.updatePatent.reset(); setFormOpen(true); }}>Edit</Button>}
        {canEdit && !patent.archived && <Button color="error" startIcon={<ArchiveOutlined />} onClick={() => { mutations.archivePatent.reset(); setArchiveOpen(true); }}>Archive</Button>}
      </Stack>} />
      <GroupBMutationError error={mutations.archivePatent.error} entity="patent" />
      <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 3 }, borderRadius: 3 }}>
        <Stack spacing={2.5}>
          <Stack direction="row" alignItems="center" spacing={1.5}><Typography variant="h6">Patent details</Typography><StatusBadge label={patent.archived ? 'ARCHIVED' : 'ACTIVE'} /></Stack>
          <Stack direction="row" useFlexGap flexWrap="wrap" gap={3}>
            <Field label="Jurisdiction" value={patent.jurisdictionCode} /><Field label="Record kind" value={patent.recordKind} />
            <Field label="Identifier" value={patent.identifierDisplay} /><Field label="Title" value={patent.title} />
            <Field label="Applicant" value={patent.applicant} /><Field label="Owner" value={patent.owner} />
            <Field label="Filing date" value={patent.filingDate} /><Field label="Publication date" value={patent.publicationDate} />
            <Field label="Grant date" value={patent.grantDate} />
          </Stack>
        </Stack>
      </Paper>
      <Paper variant="outlined" sx={{ p: { xs: 2.5, md: 3 }, borderRadius: 3 }}>
        <Stack spacing={2}>
          <Typography variant="h6">Current patent status</Typography>
          {currentStatus.isLoading ? <LoadingState label="Loading current status…" /> : currentStatus.isError ? <GroupBQueryError error={currentStatus.error} retry={() => void currentStatus.refetch()} /> : !currentStatus.data ? <EmptyState title="Current status unavailable" description="No current status response was returned." /> : <>
            {currentStatus.data.conflict && <Alert severity="warning">Multiple current status observations conflict. Review the source records before relying on this summary.</Alert>}
            {currentStatus.data.fallback && <Alert severity="info">A fallback observation was selected because no eligible verified status was available.</Alert>}
            {currentStatus.data.selected ? <Stack direction="row" useFlexGap flexWrap="wrap" gap={3}>
              <Field label="Raw status" value={currentStatus.data.selected.rawStatus} />
              <Field label="Standard status" value={currentStatus.data.selected.standardStatusCode ?? '—'} />
              <Field label="Verification" value={currentStatus.data.selected.verificationState} />
              <Field label="Effective date" value={currentStatus.data.selected.statusEffectiveDate} />
              <Field label="Observed at" value={currentStatus.data.selected.observedAt} />
            </Stack> : <EmptyState title="No current status recorded" description="No status observation is available for this patent." />}
            {currentStatus.data.competing.length > 0 && <Stack spacing={1}>
              <Typography variant="subtitle2">Competing current observations</Typography>
              {currentStatus.data.competing.map((status) => <Stack key={status.id} direction="row" spacing={1} alignItems="center"><StatusBadge label={status.verificationState} /><Typography variant="body2">{status.rawStatus}{status.statusEffectiveDate ? ` · effective ${status.statusEffectiveDate}` : ''}</Typography></Stack>)}
            </Stack>}
          </>}
        </Stack>
      </Paper>
      <Stack spacing={2}>
        <PageHeader title="Linked products" description="Product–patent associations are organizational records and do not establish legal coverage." action={canEdit && !patent.archived ? <Button variant="contained" startIcon={<Add />} onClick={() => { setEditingAssociation(null); mutations.createAssociation.reset(); setAssociationFormOpen(true); }}>Add product association</Button> : undefined} />
        <DisclaimerBanner />
        <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
          <Stack direction="row" justifyContent="flex-end" sx={{ px: 2, pt: 1 }}>
            <FormControlLabel control={<Switch checked={includeArchived} onChange={(event) => { setAssociationPage(0); setIncludeArchived(event.target.checked); }} />} label="Include archived records" />
          </Stack>
          {associations.isLoading ? <LoadingState label="Loading linked products…" /> : associations.isError ? <Stack p={2}><GroupBQueryError error={associations.error} retry={() => void associations.refetch()} /></Stack> : !associations.data ? <LoadingState label="Loading linked products…" /> : associations.data.content.length === 0 ? <EmptyState title="No linked products" description="Add an organizational association to connect this patent record to a product." /> : <DataTable columns={columns} rows={associations.data.content} getRowId={(row) => row.id} />}
          {associations.data && <GroupBPagination count={associations.data.totalElements} page={associationPage} rowsPerPage={associationSize} onPageChange={setAssociationPage} onRowsPerPageChange={(next) => { setAssociationSize(next); setAssociationPage(0); }} />}
        </Paper>
      </Stack>
      <PatentFormDialog open={formOpen} patent={patent} onClose={() => setFormOpen(false)} onSave={savePatent} />
      <AssociationFormDialog open={associationFormOpen} patentId={id} association={editingAssociation} onClose={() => setAssociationFormOpen(false)} onSave={saveAssociation} />
      <ConfirmationDialog open={archiveOpen} title="Archive patent?" message={`Archive ${patent.identifierDisplay}? This action is one-way.`} confirmLabel="Archive patent" onCancel={() => setArchiveOpen(false)} onConfirm={() => void archive()} busy={mutations.archivePatent.isPending} />
    </Stack>
  );
}

