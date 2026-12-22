import { useEffect, useState } from 'react';
import { useQueries, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Button, Chip, FormControl, InputLabel, MenuItem, Paper, Select, Stack, Table, TableBody, TableCell, TableHead, TablePagination, TableRow, TextField, Typography } from '@mui/material';
import { Link as RouterLink } from 'react-router-dom';
import { getApiErrorMessage } from '../../api/apiErrors';
import { ApiRequestError, isUnavailableOrForbidden, UNAVAILABLE_MESSAGE } from '../../components/common/ApiRequestState';
import { ConfirmationDialog } from '../../components/common/ConfirmationDialog';
import { EmptyState } from '../../components/common/EmptyState';
import { FormDialog } from '../../components/common/FormDialog';
import { LoadingState } from '../../components/common/LoadingState';
import { StatusBadge } from '../../components/common/StatusBadge';
import { matterApi, type Deadline, type DeadlineFilters, type DeadlineRequest, type SupersedeRequest, type Task, type TaskFilters, type TaskRequest } from './api';

function mutationMessage(error: unknown) {
  return isUnavailableOrForbidden(error) ? UNAVAILABLE_MESSAGE : getApiErrorMessage(error);
}

function parseOptionalId(value: string): number | null {
  if (!value.trim()) return null;
  const id = Number(value);
  return Number.isSafeInteger(id) && id > 0 ? id : Number.NaN;
}

const taskTransitions: Record<string, string[]> = {
  OPEN: ['IN_PROGRESS', 'CANCELLED'], IN_PROGRESS: ['BLOCKED', 'COMPLETED', 'CANCELLED'], BLOCKED: ['IN_PROGRESS', 'CANCELLED'],
};
const deadlineTransitions: Record<string, string[]> = { OPEN: ['COMPLETED', 'CANCELLED'] };

function TaskEditorDialog({ open, matterId, task, onClose, onSave }: {
  open: boolean; matterId: number | null; task: Task | null; onClose: () => void; onSave: (request: TaskRequest) => Promise<void>;
}) {
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [priority, setPriority] = useState('MEDIUM');
  const [patentId, setPatentId] = useState('');
  const [protectionRecordId, setProtectionRecordId] = useState('');
  const [parentMatterId, setParentMatterId] = useState(matterId ? String(matterId) : '');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    if (open) {
    setTitle(task?.title ?? ''); setDescription(task?.description ?? ''); setPriority(task?.priority ?? 'MEDIUM');
    setPatentId(task?.patentId ? String(task.patentId) : ''); setProtectionRecordId(task?.protectionRecordId ? String(task.protectionRecordId) : '');
    setParentMatterId(task?.matterId ? String(task.matterId) : matterId ? String(matterId) : ''); setError('');
    }
  }, [open, task, matterId]);
  async function submit() {
    const patent = parseOptionalId(patentId); const protection = parseOptionalId(protectionRecordId); const matter = parseOptionalId(parentMatterId);
    if (!title.trim() || [patent, protection, matter].some(Number.isNaN)) { setError('Enter a task title and valid positive record IDs.'); return; }
    setBusy(true); setError('');
    try { await onSave({ matterId: matter, patentId: patent, protectionRecordId: protection, title: title.trim(), description: description.trim() || null, priority }); }
    catch (reason) { setError(mutationMessage(reason)); } finally { setBusy(false); }
  }
  return <FormDialog open={open} title={task ? 'Edit task' : 'Create task'} submitLabel={task ? 'Save task' : 'Create task'} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
    <Stack spacing={2} sx={{ pt: 1 }}>
      {error && <Alert severity="error" role="alert">{error}</Alert>}
      <TextField label="Task title" value={title} onChange={(event) => setTitle(event.target.value)} required inputProps={{ maxLength: 250 }} />
      <TextField label="Description" value={description} onChange={(event) => setDescription(event.target.value)} multiline minRows={3} />
      <TextField label="Priority" value={priority} onChange={(event) => setPriority(event.target.value)} helperText="Use the priority value configured by the server (for example, LOW, MEDIUM or HIGH)." />
      {!matterId && <TextField label="Matter ID (optional)" type="number" value={parentMatterId} onChange={(event) => setParentMatterId(event.target.value)} />}
      {!task && <>
        <TextField label="Patent ID (optional)" type="number" value={patentId} onChange={(event) => setPatentId(event.target.value)} />
        <TextField label="Protection record ID (optional)" type="number" value={protectionRecordId} onChange={(event) => setProtectionRecordId(event.target.value)} />
      </>}
    </Stack>
  </FormDialog>;
}

function AssigneeDialog({ task, onClose, onAdd }: { task: Task | null; onClose: () => void; onAdd: (taskId: number, userId: number) => Promise<void> }) {
  const [userId, setUserId] = useState(''); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  useEffect(() => { if (task) { setUserId(''); setError(''); } }, [task]);
  async function submit() {
    const id = parseOptionalId(userId);
    if (!task || !id || Number.isNaN(id)) { setError('Enter a valid positive user ID.'); return; }
    setBusy(true); setError('');
    try { await onAdd(task.id, id); onClose(); } catch (reason) { setError(mutationMessage(reason)); } finally { setBusy(false); }
  }
  return <FormDialog open={Boolean(task)} title="Add task assignee" submitLabel="Add assignee" onClose={onClose} onSubmit={() => void submit()} busy={busy}>
    <Stack spacing={2} sx={{ pt: 1 }}>{error && <Alert severity="error">{error}</Alert>}<TextField label="User ID" type="number" value={userId} onChange={(event) => setUserId(event.target.value)} helperText="Enter the authorized user's ID." /></Stack>
  </FormDialog>;
}

function TaskPanel({ matterId, canEdit, focusedTaskId }: { matterId?: number; canEdit: boolean; focusedTaskId?: number }) {
  const client = useQueryClient();
  const [filters, setFilters] = useState<TaskFilters>({ page: 0, size: 20, matter: matterId ? String(matterId) : '', status: '', assignee: '' });
  const [editorOpen, setEditorOpen] = useState(false); const [editing, setEditing] = useState<Task | null>(null);
  const [assigneeTask, setAssigneeTask] = useState<Task | null>(null); const [error, setError] = useState('');
  const [transition, setTransition] = useState<{ task: Task; status: string } | null>(null);
  const query = useQuery({ queryKey: ['matters-work', 'tasks', filters], queryFn: () => matterApi.tasks(filters) });
  const focused = useQuery({ queryKey: ['task', focusedTaskId], queryFn: () => matterApi.task(focusedTaskId!), enabled: Boolean(focusedTaskId) });
  function refresh() { void client.invalidateQueries({ queryKey: ['matters-work', 'tasks'] }); void client.invalidateQueries({ queryKey: ['task', focusedTaskId] }); }
  async function saveTask(request: TaskRequest) {
    if (editing) await matterApi.updateTask(editing.id, request);
    else await matterApi.createTask({ ...request, matterId: matterId ?? request.matterId });
    setEditorOpen(false); setEditing(null); refresh();
  }
  async function changeStatus(task: Task, status: string) {
    if (['COMPLETED', 'CANCELLED'].includes(status)) { setTransition({ task, status }); return; }
    try { await matterApi.transitionTask(task.id, status); refresh(); } catch (reason) { setError(mutationMessage(reason)); }
  }
  async function confirmStatus() {
    if (!transition) return;
    try { await matterApi.transitionTask(transition.task.id, transition.status); setTransition(null); refresh(); } catch (reason) { setError(mutationMessage(reason)); }
  }
  async function addAssignee(taskId: number, userId: number) { await matterApi.addAssignee(taskId, userId); refresh(); }
  async function removeAssignee(taskId: number, userId: number) {
    setError(''); try { await matterApi.removeAssignee(taskId, userId); refresh(); } catch (reason) { setError(mutationMessage(reason)); }
  }
  return <Stack spacing={2}>
    <Stack direction={{ xs: 'column', md: 'row' }} justifyContent="space-between" gap={1} alignItems={{ md: 'center' }}>
      <Typography variant="h6">Tasks</Typography>{canEdit && <Button variant="contained" onClick={() => { setEditing(null); setEditorOpen(true); }}>Create task</Button>}
    </Stack>
    {error && <Alert severity="error" role="alert">{error}</Alert>}
    <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
      {!matterId && <TextField label="Matter ID" type="number" value={filters.matter} onChange={(event) => setFilters((current) => ({ ...current, page: 0, matter: event.target.value }))} />}
      <FormControl sx={{ minWidth: 175 }}><InputLabel id="task-status-filter-label">Status</InputLabel><Select labelId="task-status-filter-label" label="Status" value={filters.status} onChange={(event) => setFilters((current) => ({ ...current, page: 0, status: event.target.value }))}><MenuItem value="">All statuses</MenuItem>{['OPEN', 'IN_PROGRESS', 'BLOCKED', 'COMPLETED', 'CANCELLED'].map((status) => <MenuItem key={status} value={status}>{status.replaceAll('_', ' ')}</MenuItem>)}</Select></FormControl>
      <TextField label="Assignee user ID" type="number" value={filters.assignee} onChange={(event) => setFilters((current) => ({ ...current, page: 0, assignee: event.target.value }))} />
    </Stack>
    {focusedTaskId && (focused.isLoading ? <LoadingState label="Loading selected task…" /> : focused.isError ? <ApiRequestError error={focused.error} retry={() => void focused.refetch()} message="Task details could not be loaded." /> : focused.data ? <Paper variant="outlined" sx={{ p: 2 }}><Typography fontWeight={600}>Selected task · {focused.data.title}</Typography><Typography variant="body2">{focused.data.status} · {focused.data.priority}</Typography></Paper> : null)}
    {query.isLoading ? <LoadingState label="Loading tasks…" /> : query.isError ? <ApiRequestError error={query.error} retry={() => void query.refetch()} message="Tasks could not be loaded." /> : !query.data ? <LoadingState label="Loading tasks…" /> : query.data.content.length === 0 ? <EmptyState title="No tasks found" description="Try changing the task filters or create a task." /> : <Paper variant="outlined" sx={{ overflow: 'hidden' }}>
      <Table size="small" aria-label="Tasks"><TableHead><TableRow><TableCell scope="col">Task</TableCell><TableCell scope="col">Status</TableCell><TableCell scope="col">Priority</TableCell><TableCell scope="col">Assignees</TableCell><TableCell scope="col">Actions</TableCell></TableRow></TableHead>
        <TableBody>{query.data.content.map((task) => <TableRow key={task.id} hover>
          <TableCell><Button component={RouterLink} to={`/tasks-deadlines?taskId=${task.id}`} size="small">{task.title}</Button><Typography variant="caption" display="block" color="text.secondary">Task #{task.id}</Typography></TableCell>
          <TableCell><StatusBadge label={task.status} /></TableCell><TableCell>{task.priority}</TableCell>
          <TableCell><Stack spacing={0.5}>{task.assignees.length ? task.assignees.map((assignee) => <Stack key={assignee.userId} direction="row" spacing={0.5} alignItems="center"><Chip size="small" label={`${assignee.displayName} · ${assignee.status}`} variant={assignee.status === 'REMOVED' ? 'outlined' : 'filled'} />{canEdit && assignee.status === 'ACTIVE' && <Button size="small" onClick={() => void removeAssignee(task.id, assignee.userId)}>Remove</Button>}</Stack>) : 'Unassigned'}</Stack></TableCell>
          <TableCell><Stack direction="row" flexWrap="wrap" gap={0.5}>{canEdit && <><Button size="small" onClick={() => { setEditing(task); setEditorOpen(true); }}>Edit</Button><Button size="small" onClick={() => setAssigneeTask(task)}>Add assignee</Button>{(taskTransitions[task.status] ?? []).map((status) => <Button size="small" key={status} onClick={() => void changeStatus(task, status)}>{status.replaceAll('_', ' ')}</Button>)}</>}</Stack></TableCell>
        </TableRow>)}</TableBody>
      </Table>
      <TablePagination component="div" count={query.data.totalElements} page={filters.page} rowsPerPage={filters.size} onPageChange={(_event, page) => setFilters((current) => ({ ...current, page }))} onRowsPerPageChange={(event) => setFilters((current) => ({ ...current, page: 0, size: Number(event.target.value) }))} rowsPerPageOptions={[10, 20, 50]} />
    </Paper>}
    <TaskEditorDialog open={editorOpen} matterId={matterId ?? null} task={editing} onClose={() => { setEditorOpen(false); setEditing(null); }} onSave={saveTask} />
    <AssigneeDialog task={assigneeTask} onClose={() => setAssigneeTask(null)} onAdd={addAssignee} />
    <ConfirmationDialog open={Boolean(transition)} title={`Change task to ${transition?.status.replaceAll('_', ' ') ?? ''}?`} message="This is a terminal task status. Confirm to continue." confirmLabel="Confirm status" onCancel={() => setTransition(null)} onConfirm={() => void confirmStatus()} />
  </Stack>;
}

function DeadlineCreateDialog({ open, matterId, onClose, onSave }: { open: boolean; matterId?: number; onClose: () => void; onSave: (request: DeadlineRequest) => Promise<void> }) {
  const [kind, setKind] = useState(''); const [origin, setOrigin] = useState('INTERNAL'); const [dueDate, setDueDate] = useState(''); const [dueTime, setDueTime] = useState(''); const [timezone, setTimezone] = useState('');
  const [taskId, setTaskId] = useState(''); const [patentId, setPatentId] = useState(''); const [protectionId, setProtectionId] = useState(''); const [sourceId, setSourceId] = useState(''); const [localMatterId, setLocalMatterId] = useState(matterId ? String(matterId) : '');
  const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  useEffect(() => { if (open) { setKind(''); setOrigin('INTERNAL'); setDueDate(''); setDueTime(''); setTimezone(''); setTaskId(''); setPatentId(''); setProtectionId(''); setSourceId(''); setLocalMatterId(matterId ? String(matterId) : ''); setError(''); } }, [open, matterId]);
  async function submit() {
    const ids = [parseOptionalId(taskId), parseOptionalId(localMatterId), parseOptionalId(patentId), parseOptionalId(protectionId), parseOptionalId(sourceId)];
    if (!kind.trim() || !dueDate || ids.some(Number.isNaN)) { setError('Enter a deadline type, date and valid positive IDs.'); return; }
    setBusy(true); setError('');
    try { await onSave({ taskId: ids[0], matterId: ids[1], patentId: ids[2], protectionRecordId: ids[3], deadlineKind: kind.trim(), origin, dueDate, dueTime: dueTime || null, timezone: timezone.trim() || null, sourceReferenceId: ids[4], verificationState: null }); }
    catch (reason) { setError(mutationMessage(reason)); } finally { setBusy(false); }
  }
  return <FormDialog open={open} title="Create deadline" submitLabel="Create deadline" onClose={onClose} onSubmit={() => void submit()} busy={busy}>
    <Stack spacing={2} sx={{ pt: 1 }}>{error && <Alert severity="error">{error}</Alert>}
      <TextField label="Deadline type" value={kind} onChange={(event) => setKind(event.target.value)} required helperText="Enter the deadline kind accepted for this record." />
      <FormControl><InputLabel id="deadline-origin-label">Origin</InputLabel><Select labelId="deadline-origin-label" label="Origin" value={origin} onChange={(event) => setOrigin(event.target.value)}><MenuItem value="INTERNAL">Internal</MenuItem><MenuItem value="EXTERNAL">External</MenuItem></Select></FormControl>
      <TextField label="Due date" type="date" value={dueDate} onChange={(event) => setDueDate(event.target.value)} required InputLabelProps={{ shrink: true }} />
      <TextField label="Due time (optional)" type="time" value={dueTime} onChange={(event) => setDueTime(event.target.value)} InputLabelProps={{ shrink: true }} /><TextField label="Timezone (optional)" value={timezone} onChange={(event) => setTimezone(event.target.value)} />
      {!matterId && <TextField label="Matter ID (optional)" type="number" value={localMatterId} onChange={(event) => setLocalMatterId(event.target.value)} />}
      <TextField label="Task ID (optional)" type="number" value={taskId} onChange={(event) => setTaskId(event.target.value)} /><TextField label="Patent ID (optional)" type="number" value={patentId} onChange={(event) => setPatentId(event.target.value)} /><TextField label="Protection record ID (optional)" type="number" value={protectionId} onChange={(event) => setProtectionId(event.target.value)} /><TextField label="Source reference ID (optional)" type="number" value={sourceId} onChange={(event) => setSourceId(event.target.value)} />
    </Stack>
  </FormDialog>;
}

function SupersedeDialog({ deadline, onClose, onSave }: { deadline: Deadline | null; onClose: () => void; onSave: (id: number, request: SupersedeRequest) => Promise<void> }) {
  const [dueDate, setDueDate] = useState(''); const [dueTime, setDueTime] = useState(''); const [timezone, setTimezone] = useState(''); const [reason, setReason] = useState(''); const [sourceId, setSourceId] = useState(''); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  useEffect(() => { if (deadline) { setDueDate(''); setDueTime(''); setTimezone(''); setReason(''); setSourceId(''); setError(''); } }, [deadline]);
  async function submit() {
    const source = parseOptionalId(sourceId);
    if (!deadline || !dueDate || !reason.trim() || Number.isNaN(source)) { setError('A due date and supersession reason are required.'); return; }
    setBusy(true); setError('');
    try { await onSave(deadline.id, { dueDate, dueTime: dueTime || null, timezone: timezone.trim() || null, reason: reason.trim(), sourceReferenceId: source }); }
    catch (cause) { setError(mutationMessage(cause)); } finally { setBusy(false); }
  }
  return <FormDialog open={Boolean(deadline)} title="Supersede deadline" submitLabel="Create replacement" onClose={onClose} onSubmit={() => void submit()} busy={busy}>
    <Stack spacing={2} sx={{ pt: 1 }}>{error && <Alert severity="error">{error}</Alert>}<TextField label="Replacement due date" type="date" value={dueDate} onChange={(event) => setDueDate(event.target.value)} required InputLabelProps={{ shrink: true }} /><TextField label="Due time (optional)" type="time" value={dueTime} onChange={(event) => setDueTime(event.target.value)} InputLabelProps={{ shrink: true }} /><TextField label="Timezone (optional)" value={timezone} onChange={(event) => setTimezone(event.target.value)} /><TextField label="Reason for superseding" value={reason} onChange={(event) => setReason(event.target.value)} required multiline minRows={3} inputProps={{ maxLength: 1000 }} /><TextField label="Source reference ID (optional)" type="number" value={sourceId} onChange={(event) => setSourceId(event.target.value)} /></Stack>
  </FormDialog>;
}

function DeadlineVerifyDialog({ deadline, onClose, onSave }: { deadline: Deadline | null; onClose: () => void; onSave: (id: number, decision: 'VERIFIED' | 'REJECTED', reason: string) => Promise<void> }) {
  const [decision, setDecision] = useState<'VERIFIED' | 'REJECTED'>('VERIFIED'); const [reason, setReason] = useState(''); const [error, setError] = useState(''); const [busy, setBusy] = useState(false);
  useEffect(() => { if (deadline) { setDecision('VERIFIED'); setReason(''); setError(''); } }, [deadline]);
  async function submit() {
    if (!deadline) return;
    setBusy(true); setError(''); try { await onSave(deadline.id, decision, reason.trim()); onClose(); } catch (cause) { setError(mutationMessage(cause)); } finally { setBusy(false); }
  }
  return <FormDialog open={Boolean(deadline)} title="Deadline verification" submitLabel={decision === 'VERIFIED' ? 'Verify' : 'Reject'} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
    <Stack spacing={2} sx={{ pt: 1 }}>{error && <Alert severity="error">{error}</Alert>}<FormControl><InputLabel id="deadline-decision-label">Decision</InputLabel><Select labelId="deadline-decision-label" label="Decision" value={decision} onChange={(event) => setDecision(event.target.value as 'VERIFIED' | 'REJECTED')}><MenuItem value="VERIFIED">Verified</MenuItem><MenuItem value="REJECTED">Rejected</MenuItem></Select></FormControl><TextField label="Reason (optional)" value={reason} onChange={(event) => setReason(event.target.value)} multiline minRows={2} inputProps={{ maxLength: 1000 }} /></Stack>
  </FormDialog>;
}

function DeadlinePanel({ matterId, canEdit, canVerify, focusedDeadlineId }: { matterId?: number; canEdit: boolean; canVerify: boolean; focusedDeadlineId?: number }) {
  const client = useQueryClient(); const [filters, setFilters] = useState<DeadlineFilters>({ page: 0, size: 20, matter: matterId ? String(matterId) : '', status: '', origin: '', dueFrom: '', dueTo: '' });
  const [createOpen, setCreateOpen] = useState(false); const [superseding, setSuperseding] = useState<Deadline | null>(null); const [verifying, setVerifying] = useState<Deadline | null>(null);
  const [pendingTransition, setPendingTransition] = useState<{ deadline: Deadline; status: string } | null>(null); const [error, setError] = useState('');
  const query = useQuery({ queryKey: ['matters-work', 'deadlines', filters], queryFn: () => matterApi.deadlines(filters) });
  const focused = useQuery({ queryKey: ['deadline', focusedDeadlineId], queryFn: () => matterApi.deadline(focusedDeadlineId!), enabled: Boolean(focusedDeadlineId) });
  const superseded = query.data?.content.filter((deadline) => deadline.status === 'SUPERSEDED') ?? [];
  const replacements = useQueries({ queries: superseded.map((deadline) => ({ queryKey: ['deadline', 'replacement', deadline.id], queryFn: () => matterApi.findDeadlineReplacement(deadline.id) })) });
  function refresh() { void client.invalidateQueries({ queryKey: ['matters-work', 'deadlines'] }); void client.invalidateQueries({ queryKey: ['deadline'] }); }
  async function create(request: DeadlineRequest) { await matterApi.createDeadline(request); setCreateOpen(false); refresh(); }
  async function supersede(id: number, request: SupersedeRequest) { await matterApi.supersedeDeadline(id, request); setSuperseding(null); refresh(); }
  async function verify(id: number, state: 'VERIFIED' | 'REJECTED', reason: string) { await matterApi.verifyDeadline(id, state, reason); setVerifying(null); refresh(); }
  async function transition(status: string, deadline: Deadline) {
    if (['COMPLETED', 'CANCELLED'].includes(status)) { setPendingTransition({ deadline, status }); return; }
    try { await matterApi.transitionDeadline(deadline.id, status); refresh(); } catch (cause) { setError(mutationMessage(cause)); }
  }
  async function confirmTransition() { if (!pendingTransition) return; try { await matterApi.transitionDeadline(pendingTransition.deadline.id, pendingTransition.status); setPendingTransition(null); refresh(); } catch (cause) { setError(mutationMessage(cause)); } }
  return <Stack spacing={2}>
    <Stack direction={{ xs: 'column', md: 'row' }} justifyContent="space-between" gap={1} alignItems={{ md: 'center' }}><Typography variant="h6">Deadlines</Typography>{canEdit && <Button variant="contained" onClick={() => setCreateOpen(true)}>Create deadline</Button>}</Stack>
    {error && <Alert severity="error">{error}</Alert>}
    <Stack direction={{ xs: 'column', md: 'row' }} spacing={2}>
      {!matterId && <TextField label="Matter ID" type="number" value={filters.matter} onChange={(event) => setFilters((current) => ({ ...current, page: 0, matter: event.target.value }))} />}
      <FormControl sx={{ minWidth: 170 }}><InputLabel id="deadline-status-filter">Status</InputLabel><Select labelId="deadline-status-filter" label="Status" value={filters.status} onChange={(event) => setFilters((current) => ({ ...current, page: 0, status: event.target.value }))}><MenuItem value="">All statuses</MenuItem>{['OPEN', 'COMPLETED', 'SUPERSEDED', 'CANCELLED'].map((status) => <MenuItem key={status} value={status}>{status}</MenuItem>)}</Select></FormControl>
      <FormControl sx={{ minWidth: 150 }}><InputLabel id="deadline-origin-filter">Origin</InputLabel><Select labelId="deadline-origin-filter" label="Origin" value={filters.origin} onChange={(event) => setFilters((current) => ({ ...current, page: 0, origin: event.target.value }))}><MenuItem value="">All origins</MenuItem><MenuItem value="INTERNAL">Internal</MenuItem><MenuItem value="EXTERNAL">External</MenuItem></Select></FormControl>
      <TextField label="Due from" type="date" value={filters.dueFrom} onChange={(event) => setFilters((current) => ({ ...current, page: 0, dueFrom: event.target.value }))} InputLabelProps={{ shrink: true }} /><TextField label="Due to" type="date" value={filters.dueTo} onChange={(event) => setFilters((current) => ({ ...current, page: 0, dueTo: event.target.value }))} InputLabelProps={{ shrink: true }} />
    </Stack>
    {focusedDeadlineId && (focused.isLoading ? <LoadingState label="Loading selected deadline…" /> : focused.isError ? <ApiRequestError error={focused.error} retry={() => void focused.refetch()} message="Deadline details could not be loaded." /> : focused.data ? <Paper variant="outlined" sx={{ p: 2 }}><Typography fontWeight={600}>Selected deadline #{focused.data.id}</Typography><Typography variant="body2">{focused.data.dueDate} · {focused.data.status} · {focused.data.origin}</Typography></Paper> : null)}
    {query.isLoading ? <LoadingState label="Loading deadlines…" /> : query.isError ? <ApiRequestError error={query.error} retry={() => void query.refetch()} message="Deadlines could not be loaded." /> : !query.data ? <LoadingState label="Loading deadlines…" /> : query.data.content.length === 0 ? <EmptyState title="No deadlines found" description="Try changing the deadline filters or create a deadline." /> : <Paper variant="outlined" sx={{ overflow: 'hidden' }}>
      <Table size="small" aria-label="Matter deadlines"><TableHead><TableRow><TableCell scope="col">Deadline</TableCell><TableCell scope="col">Due</TableCell><TableCell scope="col">Status</TableCell><TableCell scope="col">Origin</TableCell><TableCell scope="col">Verification</TableCell><TableCell scope="col">Replacement</TableCell><TableCell scope="col">Actions</TableCell></TableRow></TableHead>
        <TableBody>{query.data.content.map((deadline) => {
          const replacementIndex = superseded.findIndex((item) => item.id === deadline.id);
          const replacement = replacementIndex >= 0 ? replacements[replacementIndex]?.data : undefined;
          return <TableRow key={deadline.id} hover id={`deadline-${deadline.id}`}>
            <TableCell><Button size="small" component={RouterLink} to={`/tasks-deadlines?deadlineId=${deadline.id}`}>{deadline.deadlineKind}</Button><Typography variant="caption" display="block">#{deadline.id}</Typography></TableCell>
            <TableCell>{deadline.dueDate}{deadline.dueTime ? ` · ${deadline.dueTime} ${deadline.timezone ?? ''}` : ''}</TableCell><TableCell><StatusBadge label={deadline.status} /></TableCell><TableCell>{deadline.origin}</TableCell><TableCell><StatusBadge label={deadline.verificationState} /></TableCell>
            <TableCell>{deadline.status === 'SUPERSEDED' ? replacement ? <Button size="small" component={RouterLink} to={`/tasks-deadlines?deadlineId=${replacement.id}`}>Replacement #{replacement.id}</Button> : replacements[replacementIndex]?.isError ? <ApiRequestError error={replacements[replacementIndex]?.error} retry={() => void replacements[replacementIndex]?.refetch()} message="Replacement link could not be loaded." /> : 'Finding replacement…' : deadline.supersededDeadlineId ? <Button size="small" component={RouterLink} to={`/tasks-deadlines?deadlineId=${deadline.supersededDeadlineId}`}>Replaces #{deadline.supersededDeadlineId}</Button> : '—'}</TableCell>
            <TableCell><Stack direction="row" flexWrap="wrap" gap={0.5}>{canEdit && <>{(deadlineTransitions[deadline.status] ?? []).map((status) => <Button key={status} size="small" onClick={() => void transition(status, deadline)}>{status}</Button>)}{deadline.status === 'OPEN' && <Button size="small" onClick={() => setSuperseding(deadline)}>Supersede</Button>}</>}{canVerify && deadline.status === 'OPEN' && <Button size="small" onClick={() => setVerifying(deadline)}>Verify / reject</Button>}</Stack></TableCell>
          </TableRow>;
        })}</TableBody>
      </Table>
      <TablePagination component="div" count={query.data.totalElements} page={filters.page} rowsPerPage={filters.size} onPageChange={(_event, page) => setFilters((current) => ({ ...current, page }))} onRowsPerPageChange={(event) => setFilters((current) => ({ ...current, page: 0, size: Number(event.target.value) }))} rowsPerPageOptions={[10, 20, 50]} />
    </Paper>}
    <DeadlineCreateDialog open={createOpen} matterId={matterId} onClose={() => setCreateOpen(false)} onSave={create} />
    <SupersedeDialog deadline={superseding} onClose={() => setSuperseding(null)} onSave={supersede} />
    <DeadlineVerifyDialog deadline={verifying} onClose={() => setVerifying(null)} onSave={verify} />
    <ConfirmationDialog open={Boolean(pendingTransition)} title={`Change deadline to ${pendingTransition?.status ?? ''}?`} message="This is a terminal deadline status. Confirm to continue." confirmLabel="Confirm status" onCancel={() => setPendingTransition(null)} onConfirm={() => void confirmTransition()} />
  </Stack>;
}

export function TasksPanel({ matterId, canEdit, focusedTaskId }: { matterId?: number; canEdit: boolean; focusedTaskId?: number }) {
  return <TaskPanel matterId={matterId} canEdit={canEdit} focusedTaskId={focusedTaskId} />;
}
export function DeadlinesPanel({ matterId, canEdit, canVerify, focusedDeadlineId }: { matterId?: number; canEdit: boolean; canVerify: boolean; focusedDeadlineId?: number }) {
  return <DeadlinePanel matterId={matterId} canEdit={canEdit} canVerify={canVerify} focusedDeadlineId={focusedDeadlineId} />;
}
