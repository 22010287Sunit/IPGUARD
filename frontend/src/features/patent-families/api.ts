import { apiClient } from '../../api/apiClient';
import type { PageResponse, Patent } from '../group-b/types';

export interface PatentFamily {
  familyId: number;
  name: string;
  description: string | null;
  createdByUserId: number;
  createdAt: string;
}

export interface FamilyMember {
  familyId: number;
  patentId: number;
  membershipBasis: string;
  reviewState: string;
  sourceReferenceId: number | null;
  addedByUserId: number;
  addedAt: string;
  reviewedByUserId: number | null;
  reviewedAt: string | null;
}

export type { Patent } from '../group-b/types';

export const patentFamilyApi = {
  async list(): Promise<PatentFamily[]> {
    return (await apiClient.get<PatentFamily[]>('/patent-families')).data;
  },
  async family(id: number): Promise<PatentFamily> {
    return (await apiClient.get<PatentFamily>(`/patent-families/${id}`)).data;
  },
  async members(id: number): Promise<FamilyMember[]> {
    return (await apiClient.get<FamilyMember[]>(`/patent-families/${id}/members`)).data;
  },
  async create(request: { name: string; description: string | null }): Promise<PatentFamily> {
    return (await apiClient.post<PatentFamily>('/patent-families', request)).data;
  },
  async addMember(familyId: number, request: { patentId: number; membershipBasis: string; sourceReferenceId: number | null }): Promise<FamilyMember> {
    return (await apiClient.post<FamilyMember>(`/patent-families/${familyId}/members`, request)).data;
  },
  async decide(familyId: number, patentId: number, decision: 'CONFIRMED' | 'REJECTED'): Promise<FamilyMember> {
    return (await apiClient.post<FamilyMember>(`/patent-families/${familyId}/members/${patentId}/decision`, { decision })).data;
  },
  async patents(search: string): Promise<PageResponse<Patent>> {
    return (await apiClient.get<PageResponse<Patent>>('/patents', { params: { page: 0, size: 20, search, includeArchived: false } })).data;
  },
  async patent(id: number): Promise<Patent> {
    return (await apiClient.get<Patent>(`/patents/${id}`)).data;
  },
};
