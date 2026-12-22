import { apiClient } from '../../api/apiClient';
import type { PageResponse } from '../group-b/types';

export interface Matter {
  id: number; jurisdictionId: number | null; matterNumber: string; title: string; matterType: string; status: string;
  ownerUserId: number; confidentialityClassification: string; openedOn: string; closedOn: string | null;
  createdAt: string; updatedAt: string;
}
export interface MatterOwnerOption { userId: number; displayName: string }
export type MatterRequest = Pick<Matter, 'matterNumber' | 'title' | 'matterType' | 'jurisdictionId' | 'ownerUserId' | 'confidentialityClassification' | 'openedOn'>;
export interface MatterLinkRequest { relationshipNote?: string | null }
export interface ProductLink { productId: number; productCode: string; name: string; relationshipNote: string | null; addedAt: string }
export interface PatentLink { patentId: number; jurisdictionCode: string; identifierDisplay: string; title: string | null; relationshipNote: string | null; addedAt: string }
export interface ProtectionLink { protectionRecordId: number; externalIdentifier: string | null; title: string | null; relationshipNote: string | null; addedAt: string }
export interface TaskAssignee { userId: number; email: string; displayName: string; status: string; assignedByUserId: number | null; assignedAt: string }
export interface TaskAssigneeOption { userId: number; displayName: string; email: string }
export interface Task {
  id: number; matterId: number | null; patentId: number | null; protectionRecordId: number | null; title: string;
  description: string | null; status: string; priority: string; createdByUserId: number; createdAt: string;
  completedAt: string | null; assignees: TaskAssignee[];
}
export interface TaskRequest { matterId: number | null; patentId: number | null; protectionRecordId: number | null; title: string; description: string | null; priority: string }
export interface Deadline {
  id: number; taskId: number | null; matterId: number | null; patentId: number | null; protectionRecordId: number | null;
  deadlineKind: string; origin: string; dueDate: string; dueTime: string | null; timezone: string | null; status: string;
  sourceReferenceId: number | null; verificationState: string; recordedByUserId: number; verifiedByUserId: number | null;
  supersededDeadlineId: number | null; reason: string | null; createdAt: string; updatedAt: string;
}
export interface DeadlineRequest { taskId: number | null; matterId: number | null; patentId: number | null; protectionRecordId: number | null; deadlineKind: string; origin: string; dueDate: string; dueTime: string | null; timezone: string | null; sourceReferenceId: number | null; verificationState: string | null }
export interface SupersedeRequest { dueDate: string; dueTime: string | null; timezone: string | null; reason: string; sourceReferenceId: number | null }
export interface MatterFilters { page: number; size: number; status: string; type: string; owner: string }
export interface TaskFilters { page: number; size: number; matter: string; status: string; assignee: string }
export interface DeadlineFilters { page: number; size: number; matter: string; task?: string; status: string; origin: string; dueFrom: string; dueTo: string }

function omitEmpty(values: Record<string, string | number | boolean>) {
  return Object.fromEntries(Object.entries(values).filter(([, value]) => value !== '' && value !== null && value !== undefined));
}

export const matterApi = {
  async ownerOptions(page: number, size = 50): Promise<PageResponse<MatterOwnerOption>> {
    return (await apiClient.get<PageResponse<MatterOwnerOption>>('/matters/owner-options', { params: { page, size } })).data;
  },
  async matters(filters: MatterFilters): Promise<PageResponse<Matter>> {
    const params = omitEmpty({ page: filters.page, size: filters.size, status: filters.status, type: filters.type, owner: filters.owner });
    return (await apiClient.get<PageResponse<Matter>>('/matters', { params })).data;
  },
  async matter(id: number): Promise<Matter> { return (await apiClient.get<Matter>(`/matters/${id}`)).data; },
  async createMatter(request: MatterRequest): Promise<Matter> { return (await apiClient.post<Matter>('/matters', request)).data; },
  async updateMatter(id: number, request: MatterRequest): Promise<Matter> { return (await apiClient.put<Matter>(`/matters/${id}`, request)).data; },
  async transitionMatter(id: number, status: string): Promise<Matter> { return (await apiClient.post<Matter>(`/matters/${id}/transition`, { status })).data; },
  async products(id: number): Promise<ProductLink[]> { return (await apiClient.get<ProductLink[]>(`/matters/${id}/products`)).data; },
  async patents(id: number): Promise<PatentLink[]> { return (await apiClient.get<PatentLink[]>(`/matters/${id}/patents`)).data; },
  async protections(id: number): Promise<ProtectionLink[]> { return (await apiClient.get<ProtectionLink[]>(`/matters/${id}/protections`)).data; },
  async linkProduct(matterId: number, productId: number, relationshipNote: string): Promise<void> { await apiClient.post(`/matters/${matterId}/products/${productId}`, { relationshipNote }); },
  async linkPatent(matterId: number, patentId: number, relationshipNote: string): Promise<void> { await apiClient.post(`/matters/${matterId}/patents/${patentId}`, { relationshipNote }); },
  async linkProtection(matterId: number, protectionId: number, relationshipNote: string): Promise<void> { await apiClient.post(`/matters/${matterId}/protections/${protectionId}`, { relationshipNote }); },
  async tasks(filters: TaskFilters): Promise<PageResponse<Task>> {
    const params = omitEmpty({ page: filters.page, size: filters.size, matter: filters.matter, status: filters.status, assignee: filters.assignee });
    return (await apiClient.get<PageResponse<Task>>('/tasks', { params })).data;
  },
  async task(id: number): Promise<Task> { return (await apiClient.get<Task>(`/tasks/${id}`)).data; },
  async taskAssigneeOptions(taskId: number, page: number, size = 50): Promise<PageResponse<TaskAssigneeOption>> {
    return (await apiClient.get<PageResponse<TaskAssigneeOption>>(`/tasks/${taskId}/assignee-options`, { params: { page, size } })).data;
  },
  async createTask(request: TaskRequest): Promise<Task> { return (await apiClient.post<Task>('/tasks', request)).data; },
  async updateTask(id: number, request: Pick<TaskRequest, 'title' | 'description' | 'priority'>): Promise<Task> { return (await apiClient.put<Task>(`/tasks/${id}`, request)).data; },
  async transitionTask(id: number, status: string): Promise<Task> { return (await apiClient.post<Task>(`/tasks/${id}/transition`, { status })).data; },
  async addAssignee(taskId: number, userId: number): Promise<Task> { return (await apiClient.post<Task>(`/tasks/${taskId}/assignees/${userId}`)).data; },
  async removeAssignee(taskId: number, userId: number): Promise<void> { await apiClient.delete(`/tasks/${taskId}/assignees/${userId}`); },
  async deadlines(filters: DeadlineFilters): Promise<PageResponse<Deadline>> {
    const params = omitEmpty({ page: filters.page, size: filters.size, matter: filters.matter, task: filters.task ?? '', status: filters.status, origin: filters.origin, dueFrom: filters.dueFrom, dueTo: filters.dueTo });
    return (await apiClient.get<PageResponse<Deadline>>('/deadlines', { params })).data;
  },
  async deadline(id: number): Promise<Deadline> { return (await apiClient.get<Deadline>(`/deadlines/${id}`)).data; },
  async findDeadlineReplacement(id: number): Promise<Deadline | null> {
    const old = await matterApi.deadline(id);
    let page = 0;
    let totalPages = 1;
    do {
      const results = await matterApi.deadlines({ page, size: 100, matter: old.matterId ? String(old.matterId) : '', task: old.taskId ? String(old.taskId) : '', status: '', origin: '', dueFrom: '', dueTo: '' });
      const replacement = results.content.find((candidate) => candidate.supersededDeadlineId === id);
      if (replacement) return replacement;
      totalPages = results.totalPages;
      page += 1;
    } while (page < totalPages);
    return null;
  },
  async createDeadline(request: DeadlineRequest): Promise<Deadline> { return (await apiClient.post<Deadline>('/deadlines', request)).data; },
  async supersedeDeadline(id: number, request: SupersedeRequest): Promise<Deadline> { return (await apiClient.post<Deadline>(`/deadlines/${id}/supersede`, request)).data; },
  async transitionDeadline(id: number, status: string): Promise<Deadline> { return (await apiClient.post<Deadline>(`/deadlines/${id}/transition`, { status })).data; },
  async verifyDeadline(id: number, verificationState: 'VERIFIED' | 'REJECTED', reason: string): Promise<Deadline> {
    return (await apiClient.post<Deadline>(`/deadlines/${id}/verification`, { verificationState, reason })).data;
  },
};
