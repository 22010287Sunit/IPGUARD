import { useEffect, useState } from 'react';
import { Stack, Tab, Tabs } from '@mui/material';
import { useSearchParams } from 'react-router-dom';
import { PageHeader } from '../components/common/PageHeader';
import { useAuth } from '../features/auth/AuthProvider';
import { DeadlinesPanel, TasksPanel } from '../features/matters/WorkPanels';

export function TasksDeadlinesPage() {
  const { user } = useAuth(); const [searchParams] = useSearchParams();
  const [tab, setTab] = useState(searchParams.has('deadlineId') ? 'deadlines' : 'tasks');
  const canVerify = Boolean(user?.permissions.includes('VERIFY'));
  const taskId = Number(searchParams.get('taskId'));
  const deadlineId = Number(searchParams.get('deadlineId'));
  const focusedTaskId = Number.isSafeInteger(taskId) && taskId > 0 ? taskId : undefined;
  const focusedDeadlineId = Number.isSafeInteger(deadlineId) && deadlineId > 0 ? deadlineId : undefined;
  useEffect(() => { if (searchParams.has('deadlineId')) setTab('deadlines'); else if (searchParams.has('taskId')) setTab('tasks'); }, [searchParams]);

  return <Stack spacing={3}>
    <PageHeader title="Tasks and Deadlines" description="Manage work and important dates within your authorized scope." eyebrow="MATTER WORK" />
    <Tabs value={tab} onChange={(_event, value) => setTab(value)} aria-label="Tasks and deadlines" variant="scrollable" allowScrollButtonsMobile>
      <Tab value="tasks" label="Tasks" /><Tab value="deadlines" label="Deadlines" />
    </Tabs>
    {tab === 'tasks' && <TasksPanel canEdit focusedTaskId={focusedTaskId} />}
    {tab === 'deadlines' && <DeadlinesPanel canEdit canVerify={canVerify} focusedDeadlineId={focusedDeadlineId} />}
  </Stack>;
}
