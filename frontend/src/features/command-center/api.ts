import { apiClient } from '../../api/apiClient';

export interface QueueRow {
  reason: string;
  severity: 'HIGH' | 'MEDIUM' | 'LOW';
  linkedRecord: { type: string; id: number; label: string };
  owner: { userId: number; displayName: string };
  dueDate?: string;
  ageDays?: number;
  nextAction: string;
  sourcePath: string;
}

export interface QueuePage {
  content: QueueRow[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  asOf: string;
  utcDate: string;
  dateBasis: string;
  verificationStalenessDays: number;
  deadlineWarningDays: number;
  protectionDisclaimer?: string;
}

export interface QueueCounts { total: number; byReason: Record<string, number> }
export interface Summary {
  asOf: string;
  utcDate: string;
  dateBasis: string;
  thresholds: { verificationStalenessDays: number; deadlineWarningDays: number };
  verification: QueueCounts;
  deadlines: QueueCounts;
  unassignedTasks: QueueCounts;
  protectionDisclaimer?: string;
}

export type QueueKind = 'verification' | 'deadlines' | 'tasks';

export interface QueueFilters {
  page: number;
  size: number;
  reason: string;
  matterNumber: string;
  recordType: string;
  dueDateFrom: string;
  dueDateTo: string;
}

function buildParams(filters: QueueFilters, kind: QueueKind | 'summary', activeQueue?: QueueKind) {
  const params: Record<string, string | number> = {};
  if (filters.matterNumber) params.matterNumber = filters.matterNumber;
  if (kind === 'verification' && filters.reason) params.reason = filters.reason;
  if (kind === 'verification' && filters.recordType) params.recordType = filters.recordType;
  if (kind === 'deadlines' && filters.reason) params.reason = filters.reason;
  if (kind === 'deadlines' && filters.dueDateFrom) params.dueDateFrom = filters.dueDateFrom;
  if (kind === 'deadlines' && filters.dueDateTo) params.dueDateTo = filters.dueDateTo;
  if (kind === 'summary') {
    if (activeQueue === 'verification') {
      if (filters.reason) params.verificationReason = filters.reason;
      if (filters.recordType) params.recordType = filters.recordType;
    }
    if (activeQueue === 'deadlines') {
      if (filters.reason) params.deadlineReason = filters.reason;
      if (filters.dueDateFrom) params.dueDateFrom = filters.dueDateFrom;
      if (filters.dueDateTo) params.dueDateTo = filters.dueDateTo;
    }
  }
  if (kind !== 'summary') {
    params.page = filters.page;
    params.size = filters.size;
  }
  return params;
}

export const commandCenterApi = {
  async summary(filters: QueueFilters, activeQueue: QueueKind): Promise<Summary> {
    return (await apiClient.get<Summary>('/command-center/summary', { params: buildParams(filters, 'summary', activeQueue) })).data;
  },
  async queue(kind: QueueKind, filters: QueueFilters): Promise<QueuePage> {
    const path = kind === 'verification' ? '/command-center/verification-queue'
      : kind === 'deadlines' ? '/command-center/deadline-queue' : '/command-center/unassigned-tasks-queue';
    return (await apiClient.get<QueuePage>(path, { params: buildParams(filters, kind) })).data;
  },
};
