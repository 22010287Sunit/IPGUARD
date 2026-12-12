export interface PageResponse<T> {
  content: T[];
  pageNumber: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
}

export interface Product {
  id: number;
  productCode: string;
  name: string;
  ingredient: string | null;
  strength: string | null;
  dosageForm: string | null;
  route: string | null;
  developmentCode: string | null;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export type ProductRequest = Pick<Product, 'productCode' | 'name' | 'ingredient' | 'strength' | 'dosageForm' | 'route' | 'developmentCode'>;

export interface ProductSummary {
  id: number;
  productCode: string;
  name: string;
  status: string;
}

export interface PatentSummary {
  id: number;
  jurisdictionCode: string;
  recordKind: 'APPLICATION' | 'GRANT' | string;
  identifierDisplay: string;
  title: string | null;
  archived: boolean;
}

export interface Portfolio {
  id: number;
  name: string;
  description: string | null;
  status: string;
  products: ProductSummary[];
  createdAt: string;
  updatedAt: string;
  patents: PatentSummary[];
}

export interface Patent {
  id: number;
  jurisdictionCode: string;
  recordKind: 'APPLICATION' | 'GRANT' | string;
  /** Present in the DTO, but intentionally never rendered. */
  normalizedIdentifier: string;
  identifierDisplay: string;
  title: string | null;
  applicant: string | null;
  owner: string | null;
  filingDate: string | null;
  publicationDate: string | null;
  grantDate: string | null;
  archived: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Jurisdiction {
  id: number;
  code: string;
  name: string;
}

export interface PatentDescriptionRequest {
  title: string | null;
  applicant: string | null;
  owner: string | null;
  filingDate: string | null;
  publicationDate: string | null;
  grantDate: string | null;
}

export interface StatusObservation {
  id: number;
  patentId: number;
  rawStatus: string;
  standardStatusCodeId: number | null;
  standardStatusCode: string | null;
  sourceReferenceId: number | null;
  statusEffectiveDate: string | null;
  observedAt: string;
  recordedAt: string;
  recordedByUserId: number | null;
  recordedBy: string | null;
  verificationState: string;
  verifiedByUserId: number | null;
  verifiedBy: string | null;
  verifiedAt: string | null;
  supersedesObservationId: number | null;
  correctionReason: string | null;
  notes: string | null;
  superseded: boolean;
  supersededBy: number | null;
}

export interface CurrentStatus {
  selected: StatusObservation | null;
  competing: StatusObservation[];
  conflict: boolean;
  fallback: boolean;
}

export interface SourceReferenceSummary {
  id: number;
  sourceName: string;
  sourceType: string;
  citation: string | null;
  uri: string | null;
}

export interface ProductPatentAssociation {
  id: number;
  productId: number;
  productCode: string;
  productName: string;
  productStatus: string;
  ingredient: string | null;
  strength: string | null;
  dosageForm: string | null;
  route: string | null;
  developmentCode: string | null;
  patentId: number;
  jurisdictionCode: string;
  recordKind: string;
  normalizedIdentifier: string;
  identifierDisplay: string;
  patentTitle: string | null;
  applicant: string | null;
  owner: string | null;
  filingDate: string | null;
  publicationDate: string | null;
  grantDate: string | null;
  patentArchived: boolean;
  associationType: string;
  rationale: string | null;
  reviewState: string;
  sourceReference: SourceReferenceSummary | null;
  createdByUserId: number;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  disclaimer: string;
}

export interface AssociationPageResponse extends PageResponse<ProductPatentAssociation> {
  disclaimer: string;
}

export interface ProductPatentAssociationCreateRequest {
  patentId: number;
  associationType: string;
  rationale: string | null;
  sourceReferenceId: number | null;
}

export interface ProductPatentAssociationUpdateRequest {
  rationale: string | null;
  sourceReferenceId: number | null;
}

