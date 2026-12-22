import { apiClient } from '../../api/apiClient';
import type { Jurisdiction, ProductPatentAssociation } from '../group-b/types';

export interface PageResponse<T> { content: T[]; pageNumber: number; pageSize: number; totalElements: number; totalPages: number }
export interface ProtectionType { id: number; code: string; label: string; mechanismClass: string; description: string | null; active: boolean }
export interface ProtectionRecord {
  id: number; jurisdictionCode: string; protectionTypeCode: string; protectionTypeLabel: string;
  externalIdentifier: string | null; title: string | null; authority: string | null; archived: boolean;
  createdAt: string; updatedAt: string; disclaimer?: string;
}
export interface ProtectionObservation {
  id: number; protectionRecordId: number; reportedStatus: string; startDate: string | null; endDate: string | null;
  dateSemantics: string | null; sourceReferenceId: number | null; observedAt: string; recordedAt: string;
  recordedByUserId: number; recordedBy: string; verificationState: string; verifiedByUserId: number | null;
  verifiedBy: string | null; verifiedAt: string | null; supersedesObservationId: number | null;
  correctionReason: string | null; superseded: boolean; supersededBy: number | null; disclaimer?: string;
}
export interface CurrentProtection { current: ProtectionObservation | null; competing: ProtectionObservation[]; conflict: boolean; meetsThreshold: boolean; disclaimer?: string }
export interface ProtectionProduct { protectionRecordId: number; productId: number; associationBasis: string; sourceReferenceId: number | null; reviewState: string; createdAt: string; disclaimer?: string }
export interface PatentTermObservation {
  id: number; patentId: number; dateKind: string; dateValue: string; calculationKind: string; ruleVersion: string | null;
  sourceReferenceId: number | null; recordedByUserId: number; recordedAt: string; verificationState: string;
  verifiedByUserId: number | null; verifiedAt: string | null; supersedesObservationId: number | null;
  correctionReason: string | null; superseded: boolean; supersededBy: number | null;
}
export interface CurrentPatentTerm { selected: PatentTermObservation | null; competing: PatentTermObservation[]; conflict: boolean; fallback: boolean }

export interface ProtectionFilters { page: number; size: number; jurisdictionCode: string; protectionTypeCode: string; includeArchived: boolean }

export const protectionTimelineApi = {
  async records(filters: ProtectionFilters): Promise<PageResponse<ProtectionRecord>> {
    const params: Record<string, string | number | boolean> = { page: filters.page, size: filters.size, includeArchived: filters.includeArchived };
    if (filters.jurisdictionCode) params.jurisdictionCode = filters.jurisdictionCode;
    if (filters.protectionTypeCode) params.protectionTypeCode = filters.protectionTypeCode;
    return (await apiClient.get<PageResponse<ProtectionRecord>>('/protection-records', { params })).data;
  },
  async types(): Promise<ProtectionType[]> { return (await apiClient.get<ProtectionType[]>('/protection-types')).data; },
  async jurisdictions(): Promise<Jurisdiction[]> { return (await apiClient.get<Jurisdiction[]>('/jurisdictions')).data; },
  async record(id: number): Promise<ProtectionRecord> { return (await apiClient.get<ProtectionRecord>(`/protection-records/${id}`)).data; },
  async current(id: number, threshold: string): Promise<CurrentProtection> {
    return (await apiClient.get<CurrentProtection>(`/protection-records/${id}/observations/current`, { params: { threshold } })).data;
  },
  async observations(id: number, page: number, size: number): Promise<PageResponse<ProtectionObservation>> {
    return (await apiClient.get<PageResponse<ProtectionObservation>>(`/protection-records/${id}/observations`, { params: { page, size } })).data;
  },
  async products(id: number): Promise<ProtectionProduct[]> {
    let page = 0;
    let totalPages = 1;
    const content: ProtectionProduct[] = [];
    do {
      const result = (await apiClient.get<PageResponse<ProtectionProduct>>(`/protection-records/${id}/products`, { params: { page, size: 100 } })).data;
      content.push(...result.content);
      totalPages = result.totalPages;
      page += 1;
    } while (page < totalPages);
    return content;
  },
  async productPatents(productId: number): Promise<ProductPatentAssociation[]> {
    let page = 0;
    let totalPages = 1;
    const content: ProductPatentAssociation[] = [];
    do {
      const result = (await apiClient.get<PageResponse<ProductPatentAssociation>>(`/products/${productId}/patents`, { params: { page, size: 100, includeArchived: false } })).data;
      content.push(...result.content);
      totalPages = result.totalPages;
      page += 1;
    } while (page < totalPages);
    return content;
  },
  async patentTermHistory(patentId: number, page: number, size: number): Promise<PageResponse<PatentTermObservation>> {
    return (await apiClient.get<PageResponse<PatentTermObservation>>(`/patents/${patentId}/term-observations`, { params: { page, size } })).data;
  },
  async patentTermCurrent(patentId: number): Promise<CurrentPatentTerm> {
    return (await apiClient.get<CurrentPatentTerm>(`/patents/${patentId}/term-observations/current`, { params: { minState: 'VERIFIED' } })).data;
  },
};
