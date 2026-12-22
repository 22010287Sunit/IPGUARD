import { useMemo, useState } from 'react';
import { useQueries, useQuery } from '@tanstack/react-query';
import { useSearchParams, Link as RouterLink } from 'react-router-dom';
import { Alert, Button, FormControl, FormControlLabel, InputLabel, MenuItem, Paper, Select, Stack, Switch, TablePagination, Typography } from '@mui/material';
import { DataTable, type DataColumn } from '../components/common/DataTable';
import { DisclaimerBanner } from '../components/common/DisclaimerBanner';
import { EmptyState } from '../components/common/EmptyState';
import { LoadingState } from '../components/common/LoadingState';
import { PageHeader } from '../components/common/PageHeader';
import { ApiRequestError, UNAVAILABLE_MESSAGE } from '../components/common/ApiRequestState';
import { StatusBadge } from '../components/common/StatusBadge';
import type { ProductPatentAssociation } from '../features/group-b/types';
import { protectionTimelineApi, type CurrentProtection, type PatentTermObservation, type ProtectionFilters, type ProtectionObservation, type ProtectionRecord } from '../features/protection-timeline/api';

const initialFilters: ProtectionFilters = { page: 0, size: 20, jurisdictionCode: '', protectionTypeCode: '', includeArchived: false };

function DetailField({ label, value }: { label: string; value: string | number | null | undefined }) {
  return <Stack spacing={0.25} sx={{ minWidth: { xs: '100%', sm: 170 } }}>
    <Typography variant="caption" color="text.secondary">{label}</Typography>
    <Typography variant="body2">{value ?? '—'}</Typography>
  </Stack>;
}

function UtcTimestamp({ label, value }: { label: string; value: string | null | undefined }) {
  return <DetailField label={`${label} (UTC)`} value={value ? `${value} UTC` : '—'} />;
}

function ProtectionObservationDetails({ observation }: { observation: ProtectionObservation }) {
  return <Stack spacing={2}>
    <Stack direction="row" alignItems="center" spacing={1} flexWrap="wrap"><Typography variant="h6">{observation.reportedStatus}</Typography><StatusBadge label={observation.verificationState} />{observation.superseded && <StatusBadge label="SUPERSEDED" color="default" />}</Stack>
    <Stack direction="row" useFlexGap flexWrap="wrap" gap={2.5}>
      <DetailField label="Date semantics" value={observation.dateSemantics} />
      <DetailField label="Start date" value={observation.startDate} />
      <DetailField label="End date" value={observation.endDate} />
      <DetailField label="Source reference ID" value={observation.sourceReferenceId} />
      <UtcTimestamp label="Observed at" value={observation.observedAt} />
      <UtcTimestamp label={`Recorded at · ${observation.recordedBy ?? `user ${observation.recordedByUserId}`}`} value={observation.recordedAt} />
      <UtcTimestamp label={`Verified at · ${observation.verifiedBy ?? (observation.verifiedByUserId ? `user ${observation.verifiedByUserId}` : 'not verified')}`} value={observation.verifiedAt} />
      {observation.supersedesObservationId && <DetailField label="Corrects observation" value={`#${observation.supersedesObservationId}`} />}
      {observation.supersededBy && <DetailField label="Superseded by observation" value={`#${observation.supersededBy}`} />}
      {observation.correctionReason && <DetailField label="Correction reason" value={observation.correctionReason} />}
    </Stack>
  </Stack>;
}

function ProtectionCandidateTable({ current }: { current: CurrentProtection }) {
  const candidates = [...(current.current ? [current.current] : []), ...current.competing];
  if (candidates.length === 0) return <EmptyState title="No current observation" description="No observation is available for this protection record." />;
  return <>
    {current.conflict && <Alert severity="warning" role="alert"><strong>Conflicting values: review required</strong></Alert>}
    {!current.meetsThreshold && <Alert severity="info" role="status">Not verified: showing the real observation state because no observation meets the selected threshold.</Alert>}
    <Button href="#protection-observation-history" size="small" sx={{ alignSelf: 'flex-start' }}>View observation history</Button>
    <Stack direction={{ xs: 'column', xl: 'row' }} spacing={2} alignItems="stretch">
      {candidates.map((observation, index) => <Paper variant="outlined" key={observation.id} sx={{ p: 2, flex: 1, minWidth: 0 }}>
        <Typography variant="overline" color="text.secondary">{index === 0 && current.current?.id === observation.id ? 'Selected observation' : `Competing observation ${index}`}</Typography>
        <ProtectionObservationDetails observation={observation} />
        <DisclaimerBanner />
      </Paper>)}
    </Stack>
  </>;
}

function TermObservationDetails({ observation }: { observation: PatentTermObservation }) {
  return <Stack spacing={1.5}>
    <Stack direction="row" alignItems="center" spacing={1}><Typography variant="subtitle1">{observation.dateKind}: {observation.dateValue}</Typography><StatusBadge label={observation.verificationState} />{observation.superseded && <StatusBadge label="SUPERSEDED" />}</Stack>
    <Stack direction="row" useFlexGap flexWrap="wrap" gap={2.5}>
      <DetailField label="Calculation kind" value={observation.calculationKind} /><DetailField label="Rule version" value={observation.ruleVersion} />
      <DetailField label="Source reference ID" value={observation.sourceReferenceId} /><UtcTimestamp label="Recorded at" value={observation.recordedAt} />
      <UtcTimestamp label="Verified at" value={observation.verifiedAt} />
      {observation.supersedesObservationId && <DetailField label="Corrects observation" value={`#${observation.supersedesObservationId}`} />}
      {observation.supersededBy && <DetailField label="Superseded by observation" value={`#${observation.supersededBy}`} />}
      {observation.correctionReason && <DetailField label="Correction reason" value={observation.correctionReason} />}
    </Stack>
  </Stack>;
}

function TimelineDetail({ recordId, record, onClose }: { recordId: number; record: ProtectionRecord; onClose: () => void }) {
  const [threshold, setThreshold] = useState('VERIFIED');
  const [historyPage, setHistoryPage] = useState(0);
  const [termPages, setTermPages] = useState<Record<number, number>>({});
  const current = useQuery({ queryKey: ['protection-timeline', 'current', recordId, threshold], queryFn: () => protectionTimelineApi.current(recordId, threshold) });
  const history = useQuery({ queryKey: ['protection-timeline', 'history', recordId, historyPage], queryFn: () => protectionTimelineApi.observations(recordId, historyPage, 20) });
  const products = useQuery({ queryKey: ['protection-timeline', 'products', recordId], queryFn: () => protectionTimelineApi.products(recordId) });
  const productIds = useMemo(() => products.data?.map((item) => item.productId) ?? [], [products.data]);
  const patentLists = useQueries({ queries: productIds.map((productId) => ({ queryKey: ['protection-timeline', 'product-patents', productId], queryFn: () => protectionTimelineApi.productPatents(productId) })) });
  const patents = useMemo(() => {
    const unique = new Map<number, ProductPatentAssociation>();
    patentLists.forEach((query) => query.data?.forEach((patent) => unique.set(patent.patentId, patent)));
    return [...unique.values()];
  }, [patentLists]);
  const termData = useQueries({ queries: patents.map((patent) => ({ queryKey: ['protection-timeline', 'term-history', patent.patentId, termPages[patent.patentId] ?? 0], queryFn: () => protectionTimelineApi.patentTermHistory(patent.patentId, termPages[patent.patentId] ?? 0, 20) })) });
  const termCurrent = useQueries({ queries: patents.map((patent) => ({ queryKey: ['protection-timeline', 'term-current', patent.patentId], queryFn: () => protectionTimelineApi.patentTermCurrent(patent.patentId) })) });
  const productQueryError = products.isError ? products.error : patentLists.find((query) => query.isError)?.error;

  return <Stack spacing={3}>
    <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ sm: 'center' }} gap={1}>
      <PageHeader title={record.title || record.externalIdentifier || `Protection record ${record.id}`} description={`${record.jurisdictionCode} · ${record.protectionTypeLabel}`} eyebrow="PROTECTION RECORD" />
      <Button onClick={onClose}>Back to timeline</Button>
    </Stack>
    <DisclaimerBanner />
    <Paper variant="outlined" sx={{ p: 2.5 }}>
      <Stack spacing={2}>
        <Typography variant="h6">Protection record</Typography>
        <Stack direction="row" useFlexGap flexWrap="wrap" gap={3}>
          <DetailField label="Jurisdiction" value={record.jurisdictionCode} /><DetailField label="Protection type" value={record.protectionTypeLabel} />
          <DetailField label="Identifier" value={record.externalIdentifier} /><DetailField label="Authority" value={record.authority} />
          <DetailField label="Archived" value={record.archived ? 'Yes' : 'No'} />
        </Stack>
      </Stack>
    </Paper>
    <Paper variant="outlined" sx={{ p: 2.5 }}>
      <Stack spacing={2}>
        <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ sm: 'center' }} gap={1}>
          <Typography variant="h6">Regulatory exclusivity and other protection observations</Typography>
          <FormControl sx={{ minWidth: 220 }}>
            <InputLabel id="protection-threshold-label">Verification threshold</InputLabel>
            <Select labelId="protection-threshold-label" label="Verification threshold" value={threshold} onChange={(event) => setThreshold(event.target.value)}>
              {['UNVERIFIED', 'PENDING_REVIEW', 'VERIFIED'].map((state) => <MenuItem key={state} value={state}>{state.replaceAll('_', ' ')}</MenuItem>)}
            </Select>
          </FormControl>
        </Stack>
        {current.isLoading ? <LoadingState label="Loading current observation…" /> : current.isError ? <ApiRequestError error={current.error} retry={() => void current.refetch()} message="The current observation could not be loaded." /> : current.data ? <ProtectionCandidateTable current={current.data} /> : null}
      </Stack>
    </Paper>
    <Paper variant="outlined" sx={{ p: 2.5 }}>
      <Stack spacing={2}>
        <Typography id="protection-observation-history" variant="h6">Observation history</Typography>
        {history.isLoading ? <LoadingState label="Loading observation history…" /> : history.isError ? <ApiRequestError error={history.error} retry={() => void history.refetch()} message="Observation history could not be loaded." /> : !history.data ? <LoadingState label="Loading observation history…" /> : history.data.content.length === 0 ? <EmptyState title="No observations recorded" description="This record has no observation history." /> : <Stack spacing={2}>
          <Typography variant="caption" color="text.secondary">Newest recorded observations first. Corrections remain linked to their superseded records.</Typography>
          {history.data.content.map((observation) => <Paper key={observation.id} variant="outlined" sx={{ p: 2 }}><ProtectionObservationDetails observation={observation} /><DisclaimerBanner /></Paper>)}
          <TablePagination component="div" count={history.data.totalElements} page={historyPage} rowsPerPage={20} onPageChange={(_event, page) => setHistoryPage(page)} rowsPerPageOptions={[20]} />
        </Stack>}
      </Stack>
    </Paper>
    <Paper variant="outlined" sx={{ p: 2.5 }}>
      <Stack spacing={2}>
        <Typography variant="h6">Patent term and expiry observations</Typography>
        <Alert severity="info">Patent term dates are shown separately from this protection record. No expiry date is inferred from an association.</Alert>
        {products.isLoading ? <LoadingState label="Loading operational associations…" /> : productQueryError ? <ApiRequestError error={productQueryError} retry={() => { void products.refetch(); patentLists.filter((query) => query.isError).forEach((query) => void query.refetch()); }} message="Operational associations could not be loaded." /> : !products.data || products.data.length === 0 ? <EmptyState title="No operational product associations" description="There are no linked products from which to show related patent term records." /> : <Stack spacing={2}>
          {products.data.map((association) => <Paper key={association.productId} variant="outlined" sx={{ p: 2 }}>
            <Typography fontWeight={600}>Operational association · Product ID {association.productId}</Typography>
            <Typography variant="body2" color="text.secondary">Basis: {association.associationBasis} · Review state: {association.reviewState} · Source reference: {association.sourceReferenceId ?? '—'}</Typography>
            <DisclaimerBanner />
          </Paper>)}
          {patentLists.some((query) => query.isLoading) ? <LoadingState label="Loading linked patents…" /> : patents.length === 0 ? <EmptyState title="No linked patent terms" description="No patent associations were returned for the linked products." /> : patents.map((patent, index) => {
            const terms = termData[index];
            const currentTerm = termCurrent[index];
            const termCandidates = currentTerm?.data ? [...(currentTerm.data.selected ? [currentTerm.data.selected] : []), ...currentTerm.data.competing] : [];
            return <Paper key={patent.patentId} variant="outlined" sx={{ p: 2 }}>
              <Stack spacing={2}>
                <PageHeader title={`${patent.identifierDisplay} · ${patent.jurisdictionCode}`} description={patent.patentTitle || undefined} action={<Button component={RouterLink} to={`/patents/${patent.patentId}`}>Open patent</Button>} />
                {currentTerm?.isError ? <ApiRequestError error={currentTerm.error} retry={() => void currentTerm.refetch()} message="Current patent term could not be loaded." /> : currentTerm?.isLoading ? <LoadingState label="Loading current patent term…" /> : currentTerm?.data ? <>
                  {currentTerm.data.conflict && <Alert severity="warning"><strong>Conflicting values: review required</strong></Alert>}
                  {currentTerm.data.fallback && <Alert severity="info">Not verified: showing the current real state because no verified observation is available.</Alert>}
                  <Stack direction={{ xs: 'column', xl: 'row' }} spacing={2} alignItems="stretch">{termCandidates.map((observation) => <Paper key={observation.id} variant="outlined" sx={{ p: 1.5, flex: 1, minWidth: 0 }}><TermObservationDetails observation={observation} /><Button href={`#patent-term-history-${patent.patentId}`} size="small" sx={{ mt: 1 }}>View patent term history</Button><DisclaimerBanner /></Paper>)}</Stack>
                  {!currentTerm.data.selected && currentTerm.data.competing.length === 0 && <Typography color="text.secondary">No patent term observation is available.</Typography>}
                </> : null}
                {terms?.isError ? <ApiRequestError error={terms.error} retry={() => void terms.refetch()} message="Patent term history could not be loaded." /> : terms?.isLoading ? <LoadingState label="Loading patent term history…" /> : terms?.data?.content.length ? <Stack spacing={1.5}>
                  <Typography id={`patent-term-history-${patent.patentId}`} variant="subtitle2">Patent term history · newest recorded first</Typography>
                  {terms.data.content.map((observation) => <Paper key={observation.id} variant="outlined" sx={{ p: 1.5 }}><TermObservationDetails observation={observation} /><DisclaimerBanner /></Paper>)}
                  <TablePagination component="div" count={terms.data.totalElements} page={termPages[patent.patentId] ?? 0} rowsPerPage={20} onPageChange={(_event, page) => setTermPages((current) => ({ ...current, [patent.patentId]: page }))} rowsPerPageOptions={[20]} />
                </Stack> : <EmptyState title="No patent term observations" description="This patent has no recorded term history." />}
              </Stack>
            </Paper>;
          })}
        </Stack>}
      </Stack>
    </Paper>
  </Stack>;
}

export function ProtectionTimelinePage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [filters, setFilters] = useState<ProtectionFilters>(initialFilters);
  const selectedId = Number(searchParams.get('recordId'));
  const validSelectedId = Number.isSafeInteger(selectedId) && selectedId > 0 ? selectedId : 0;
  const list = useQuery({ queryKey: ['protection-timeline', 'records', filters], queryFn: () => protectionTimelineApi.records(filters) });
  const detail = useQuery({ queryKey: ['protection-timeline', 'record', validSelectedId], queryFn: () => protectionTimelineApi.record(validSelectedId), enabled: validSelectedId > 0 });
  const jurisdictions = useQuery({ queryKey: ['jurisdictions'], queryFn: () => protectionTimelineApi.jurisdictions(), staleTime: 300000 });
  const types = useQuery({ queryKey: ['protection-types'], queryFn: () => protectionTimelineApi.types(), staleTime: 300000 });
  const columns: DataColumn<ProtectionRecord>[] = [
    { key: 'identifier', header: 'Record', render: (row) => <Stack spacing={0.25}><Typography fontWeight={600}>{row.title || row.externalIdentifier || `Record ${row.id}`}</Typography><Typography variant="caption" color="text.secondary">{row.externalIdentifier || '—'}</Typography></Stack> },
    { key: 'jurisdiction', header: 'Jurisdiction', render: (row) => row.jurisdictionCode },
    { key: 'type', header: 'Protection type', render: (row) => row.protectionTypeLabel },
    { key: 'archive', header: 'Record state', render: (row) => row.archived ? 'Archived' : 'Active' },
    { key: 'action', header: 'Details', render: (row) => <Button size="small" onClick={() => setSearchParams({ recordId: String(row.id) })}>View timeline</Button> },
  ];

  return <Stack spacing={3}>
    <PageHeader title="Protection Timeline" description="Review distinct patent term and regulatory protection records." eyebrow="PROTECTION RECORDS" />
    <DisclaimerBanner />
    <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ md: 'center' }}>
        {jurisdictions.isError ? <ApiRequestError error={jurisdictions.error} retry={() => void jurisdictions.refetch()} message="Jurisdictions could not be loaded." /> : <FormControl sx={{ minWidth: 200 }}>
          <InputLabel id="timeline-jurisdiction-label">Jurisdiction</InputLabel><Select labelId="timeline-jurisdiction-label" label="Jurisdiction" value={filters.jurisdictionCode} onChange={(event) => setFilters((current) => ({ ...current, page: 0, jurisdictionCode: event.target.value }))}>
            <MenuItem value="">All jurisdictions</MenuItem>{(jurisdictions.data ?? []).map((item) => <MenuItem key={item.id} value={item.code}>{item.code} · {item.name}</MenuItem>)}
          </Select>
        </FormControl>}
        {types.isError ? <ApiRequestError error={types.error} retry={() => void types.refetch()} message="Protection types could not be loaded." /> : <FormControl sx={{ minWidth: 220 }}>
          <InputLabel id="timeline-type-label">Protection type</InputLabel><Select labelId="timeline-type-label" label="Protection type" value={filters.protectionTypeCode} onChange={(event) => setFilters((current) => ({ ...current, page: 0, protectionTypeCode: event.target.value }))}>
            <MenuItem value="">All protection types</MenuItem>{(types.data ?? []).map((item) => <MenuItem key={item.id} value={item.code}>{item.label}</MenuItem>)}
          </Select>
        </FormControl>}
        <FormControlLabel control={<Switch checked={filters.includeArchived} onChange={(event) => setFilters((current) => ({ ...current, page: 0, includeArchived: event.target.checked }))} />} label="Include archived" />
      </Stack>
    </Paper>
    {list.isLoading ? <LoadingState label="Loading protection records…" /> : list.isError ? <ApiRequestError error={list.error} retry={() => void list.refetch()} message="Protection records could not be loaded." /> : !list.data ? <LoadingState label="Loading protection records…" /> : list.data.content.length === 0 ? <EmptyState title="No protection records found" description="Try another jurisdiction or protection type, or include archived records." /> : <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
      <DataTable columns={columns} rows={list.data.content} getRowId={(row) => row.id} />
      <TablePagination component="div" count={list.data.totalElements} page={filters.page} rowsPerPage={filters.size} onPageChange={(_event, page) => setFilters((current) => ({ ...current, page }))} onRowsPerPageChange={(event) => setFilters((current) => ({ ...current, page: 0, size: Number(event.target.value) }))} rowsPerPageOptions={[10, 20, 50]} />
    </Paper>}
    {validSelectedId > 0 && (detail.isLoading ? <LoadingState label="Loading protection detail…" /> : detail.isError ? <ApiRequestError error={detail.error} retry={() => void detail.refetch()} message="Protection details could not be loaded." /> : detail.data ? <TimelineDetail key={validSelectedId} recordId={validSelectedId} record={detail.data} onClose={() => setSearchParams({})} /> : null)}
    {validSelectedId === 0 && searchParams.has('recordId') && <Alert severity="info" role="status">{UNAVAILABLE_MESSAGE}</Alert>}
  </Stack>;
}
