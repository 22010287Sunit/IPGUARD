import { useEffect, useMemo, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Alert, Box, Button, Chip, FormControl, InputLabel, MenuItem, Paper, Select, Stack, Table, TableBody, TableCell, TableHead, TablePagination, TableRow, Tabs, Tab, TextField, Typography } from '@mui/material';
import { Link as RouterLink } from 'react-router-dom';
import { PageHeader } from '../components/common/PageHeader';
import { LoadingState } from '../components/common/LoadingState';
import { EmptyState } from '../components/common/EmptyState';
import { ApiRequestError } from '../components/common/ApiRequestState';
import { commandCenterApi, type QueueFilters, type QueueKind, type QueueRow, type Summary } from '../features/command-center/api';

const initialFilters: QueueFilters = { page: 0, size: 20, reason: '', matterNumber: '', recordType: '', dueDateFrom: '', dueDateTo: '' };
const queueTitles: Record<QueueKind, string> = { verification: 'Verification', deadlines: 'Deadlines', tasks: 'Unassigned tasks' };
function severityColor(severity: QueueRow['severity']): 'error' | 'warning' | 'success' {
  if (severity === 'HIGH') return 'error';
  if (severity === 'MEDIUM') return 'warning';
  return 'success';
}

function sourceRoute(row: QueueRow): string | null {
  const path = row.sourcePath;
  if (/^\/api\/patents\/(\d+)\/(status-observations|term-observations)/.test(path)) {
    return `/patents/${path.match(/^\/api\/patents\/(\d+)/)?.[1]}`;
  }
  if (/^\/api\/protection-records\/(\d+)\/observations/.test(path)) {
    return `/protection-timeline?recordId=${path.match(/^\/api\/protection-records\/(\d+)/)?.[1]}`;
  }
  if (/^\/api\/(tasks|deadlines)\/\d+/.test(path)) {
    return `/tasks-deadlines?${path.includes('/tasks/') ? 'taskId' : 'deadlineId'}=${row.linkedRecord.id}`;
  }
  return null;
}

function QueueTable({ rows }: { rows: QueueRow[] }) {
  return <Table size="small" aria-label="Command Center queue">
    <TableHead><TableRow>
      <TableCell scope="col">Reason</TableCell><TableCell scope="col">Severity</TableCell><TableCell scope="col">Linked record</TableCell>
      <TableCell scope="col">Owner</TableCell><TableCell scope="col">Due date / age</TableCell><TableCell scope="col">Next action</TableCell>
    </TableRow></TableHead>
    <TableBody>{rows.map((row) => {
      const href = sourceRoute(row);
      return <TableRow hover key={`${row.linkedRecord.type}-${row.linkedRecord.id}`}>
        <TableCell><Chip size="small" variant="outlined" label={row.reason.replaceAll('_', ' ')} /></TableCell>
        <TableCell><Chip size="small" color={severityColor(row.severity)} label={row.severity} aria-label={`Severity ${row.severity.toLowerCase()}`} /></TableCell>
        <TableCell>{href ? <Button component={RouterLink} to={href} size="small" sx={{ justifyContent: 'flex-start', textAlign: 'left' }}>{row.linkedRecord.label}</Button> : <Stack><Typography>{row.linkedRecord.label}</Typography><Typography variant="caption" color="text.secondary">{row.sourcePath}</Typography></Stack>}</TableCell>
        <TableCell>{row.owner?.displayName ?? '—'}</TableCell>
        <TableCell>{row.dueDate ?? (row.ageDays !== undefined ? `${row.ageDays} days old` : '—')}</TableCell>
        <TableCell>{row.nextAction}</TableCell>
      </TableRow>;
    })}</TableBody>
  </Table>;
}

function SummaryCards({ summary }: { summary: Summary }) {
  const entries = [
    ['Verification', summary.verification], ['Deadlines', summary.deadlines], ['Unassigned tasks', summary.unassignedTasks],
  ] as const;
  return <Stack spacing={2}>
    <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
      {entries.map(([title, counts]) => <Paper key={title} variant="outlined" sx={{ p: 2, flex: 1 }}>
        <Typography variant="overline" color="text.secondary">{title}</Typography>
        <Typography variant="h4">{counts.total}</Typography>
        <Stack direction="row" useFlexGap flexWrap="wrap" gap={0.75} sx={{ mt: 1 }}>
          {Object.entries(counts.byReason).map(([reason, count]) => <Chip key={reason} size="small" variant="outlined" label={`${reason.replaceAll('_', ' ')}: ${count}`} />)}
        </Stack>
      </Paper>)}
    </Stack>
    <Typography variant="caption" color="text.secondary">As of {summary.asOf} UTC · Date basis: {summary.dateBasis} ({summary.utcDate}) · Verification staleness: {summary.thresholds.verificationStalenessDays} days · Deadline warning: {summary.thresholds.deadlineWarningDays} days</Typography>
    {summary.protectionDisclaimer && <Alert severity="info">{summary.protectionDisclaimer}</Alert>}
  </Stack>;
}

export function CommandCenterPage() {
  const [kind, setKind] = useState<QueueKind>('verification');
  const [filters, setFilters] = useState<QueueFilters>(initialFilters);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const activeFilters = useMemo(() => ({ ...filters, page, size }), [filters, page, size]);
  const summary = useQuery({ queryKey: ['command-center', 'summary', kind, filters], queryFn: () => commandCenterApi.summary(filters, kind) });
  const queue = useQuery({ queryKey: ['command-center', kind, activeFilters], queryFn: () => commandCenterApi.queue(kind, activeFilters) });
  useEffect(() => setPage(0), [kind, filters]);

  function update<K extends keyof QueueFilters>(key: K, value: QueueFilters[K]) {
    setFilters((current) => ({ ...current, [key]: value }));
  }
  function clearFilters() { setFilters(initialFilters); setPage(0); }
  const reasons = kind === 'verification' ? ['UNVERIFIED', 'PENDING_REVIEW', 'STALE_VERIFICATION'] : kind === 'deadlines' ? ['OVERDUE', 'APPROACHING'] : ['UNASSIGNED'];

  return <Stack spacing={3}>
    <PageHeader title="Command Center" description="Review authorized verification, deadline, and unassigned work queues." eyebrow="OVERVIEW" />
    {summary.isLoading ? <LoadingState label="Loading Command Center summary…" /> : summary.isError ? <ApiRequestError error={summary.error} retry={() => void summary.refetch()} message="The Command Center summary could not be loaded." /> : summary.data ? <SummaryCards summary={summary.data} /> : null}
    <Paper variant="outlined" sx={{ p: 2, borderRadius: 3 }}>
      <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} alignItems={{ md: 'center' }}>
        <TextField label="Matter Number" placeholder="Enter exact matter number" type="text" value={filters.matterNumber}
          onChange={(event) => update('matterNumber', event.target.value)} InputLabelProps={{ shrink: true }} />
        <FormControl sx={{ minWidth: 190 }}>
          <InputLabel id="queue-reason-label">Reason</InputLabel>
          <Select labelId="queue-reason-label" label="Reason" value={filters.reason} onChange={(event) => update('reason', event.target.value)}>
            <MenuItem value="">All reasons</MenuItem>{reasons.map((reason) => <MenuItem key={reason} value={reason}>{reason.replaceAll('_', ' ')}</MenuItem>)}
          </Select>
        </FormControl>
        {kind === 'verification' && <FormControl sx={{ minWidth: 230 }}>
          <InputLabel id="queue-record-type-label">Record type</InputLabel>
          <Select labelId="queue-record-type-label" label="Record type" value={filters.recordType} onChange={(event) => update('recordType', event.target.value)}>
            <MenuItem value="">All record types</MenuItem>
            {['PATENT_STATUS_OBSERVATION', 'PATENT_TERM_OBSERVATION', 'PROTECTION_OBSERVATION'].map((type) => <MenuItem key={type} value={type}>{type.replaceAll('_', ' ')}</MenuItem>)}
          </Select>
        </FormControl>}
        {kind === 'deadlines' && <>
          <TextField label="Due from" type="date" value={filters.dueDateFrom} onChange={(event) => update('dueDateFrom', event.target.value)} InputLabelProps={{ shrink: true }} />
          <TextField label="Due to" type="date" value={filters.dueDateTo} onChange={(event) => update('dueDateTo', event.target.value)} InputLabelProps={{ shrink: true }} />
        </>}
        <Button onClick={clearFilters}>Clear filters</Button>
      </Stack>
    </Paper>
    <Paper variant="outlined" sx={{ borderRadius: 3, overflow: 'hidden' }}>
      <Tabs value={kind} onChange={(_event, value: QueueKind) => {
        setKind(value);
        setFilters((current) => ({ ...current, reason: '', recordType: '', dueDateFrom: '', dueDateTo: '' }));
        setPage(0);
      }} aria-label="Command Center queues" variant="scrollable" allowScrollButtonsMobile>
        {(Object.keys(queueTitles) as QueueKind[]).map((tab) => <Tab key={tab} value={tab} label={queueTitles[tab]} />)}
      </Tabs>
      {queue.isLoading ? <LoadingState label={`Loading ${queueTitles[kind].toLowerCase()} queue…`} /> : queue.isError ? <Box p={2}><ApiRequestError error={queue.error} retry={() => void queue.refetch()} message="The queue could not be loaded." /></Box> : !queue.data ? <LoadingState label="Loading queue…" /> : queue.data.content.length === 0 ? <EmptyState title={`No ${queueTitles[kind].toLowerCase()} items`} description="Try changing the filters or select another queue." /> : <QueueTable rows={queue.data.content} />}
      {queue.data?.protectionDisclaimer && <Box p={2}><Alert severity="info">{queue.data.protectionDisclaimer}</Alert></Box>}
      {queue.data && <TablePagination component="div" count={queue.data.totalElements} page={page} rowsPerPage={size} onPageChange={(_event, next) => setPage(next)} onRowsPerPageChange={(event) => { setSize(Number(event.target.value)); setPage(0); }} rowsPerPageOptions={[10, 20, 50]} />}
    </Paper>
  </Stack>;
}
