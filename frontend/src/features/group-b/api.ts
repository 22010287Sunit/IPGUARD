import { apiClient } from '../../api/apiClient';
import type {
  AssociationPageResponse,
  CurrentStatus,
  Jurisdiction,
  PageResponse,
  Patent,
  PatentDescriptionRequest,
  Product,
  ProductPatentAssociation,
  ProductPatentAssociationCreateRequest,
  ProductPatentAssociationUpdateRequest,
  ProductRequest,
  Portfolio,
} from './types';

export interface ListParams {
  page: number;
  size: number;
  search: string;
  includeArchived: boolean;
}

export interface PatentListParams extends ListParams {
  jurisdictionCode: string;
  recordKind: string;
}

export const groupBApi = {
  async jurisdictions(): Promise<Jurisdiction[]> {
    const response = await apiClient.get<Jurisdiction[]>('/jurisdictions');
    return response.data;
  },
  async products(params: ListParams): Promise<PageResponse<Product>> {
    const response = await apiClient.get<PageResponse<Product>>('/products', { params });
    return response.data;
  },
  async product(id: number): Promise<Product> {
    const response = await apiClient.get<Product>(`/products/${id}`);
    return response.data;
  },
  async createProduct(request: ProductRequest): Promise<Product> {
    const response = await apiClient.post<Product>('/products', request);
    return response.data;
  },
  async updateProduct(id: number, request: ProductRequest): Promise<Product> {
    const response = await apiClient.put<Product>(`/products/${id}`, request);
    return response.data;
  },
  async archiveProduct(id: number): Promise<Product> {
    const response = await apiClient.post<Product>(`/products/${id}/archive`);
    return response.data;
  },

  async portfolios(params: ListParams): Promise<PageResponse<Portfolio>> {
    const response = await apiClient.get<PageResponse<Portfolio>>('/portfolios', { params });
    return response.data;
  },
  async portfolio(id: number): Promise<Portfolio> {
    const response = await apiClient.get<Portfolio>(`/portfolios/${id}`);
    return response.data;
  },
  async createPortfolio(request: { name: string; description: string | null }): Promise<Portfolio> {
    const response = await apiClient.post<Portfolio>('/portfolios', request);
    return response.data;
  },
  async archivePortfolio(id: number): Promise<Portfolio> {
    const response = await apiClient.post<Portfolio>(`/portfolios/${id}/archive`);
    return response.data;
  },
  async assignProduct(portfolioId: number, productId: number): Promise<Portfolio> {
    const response = await apiClient.put<Portfolio>(`/portfolios/${portfolioId}/products/${productId}`);
    return response.data;
  },
  async removeProduct(portfolioId: number, productId: number): Promise<void> {
    await apiClient.delete(`/portfolios/${portfolioId}/products/${productId}`);
  },
  async assignPatent(portfolioId: number, patentId: number): Promise<Portfolio> {
    const response = await apiClient.put<Portfolio>(`/portfolios/${portfolioId}/patents/${patentId}`);
    return response.data;
  },
  async removePatent(portfolioId: number, patentId: number): Promise<void> {
    await apiClient.delete(`/portfolios/${portfolioId}/patents/${patentId}`);
  },

  async patents(params: PatentListParams): Promise<PageResponse<Patent>> {
    const requestParams = { ...params };
    if (!requestParams.jurisdictionCode) delete (requestParams as Partial<PatentListParams>).jurisdictionCode;
    if (!requestParams.recordKind) delete (requestParams as Partial<PatentListParams>).recordKind;
    const response = await apiClient.get<PageResponse<Patent>>('/patents', { params: requestParams });
    return response.data;
  },
  async patent(id: number): Promise<Patent> {
    const response = await apiClient.get<Patent>(`/patents/${id}`);
    return response.data;
  },
  async createPatent(request: {
    jurisdictionCode: string;
    recordKind: 'APPLICATION' | 'GRANT';
    identifierDisplay: string;
    title: string | null;
    applicant: string | null;
    owner: string | null;
    filingDate: string | null;
    publicationDate: string | null;
    grantDate: string | null;
  }): Promise<Patent> {
    const response = await apiClient.post<Patent>('/patents', request);
    return response.data;
  },
  async updatePatent(id: number, request: PatentDescriptionRequest): Promise<Patent> {
    const response = await apiClient.put<Patent>(`/patents/${id}`, request);
    return response.data;
  },
  async archivePatent(id: number): Promise<Patent> {
    const response = await apiClient.post<Patent>(`/patents/${id}/archive`);
    return response.data;
  },
  async currentPatentStatus(id: number): Promise<CurrentStatus> {
    const response = await apiClient.get<CurrentStatus>(`/patents/${id}/current-status`);
    return response.data;
  },

  async productAssociations(productId: number, page: number, size: number, includeArchived: boolean): Promise<AssociationPageResponse> {
    const response = await apiClient.get<AssociationPageResponse>(`/products/${productId}/patents`, {
      params: { page, size, includeArchived },
    });
    return response.data;
  },
  async patentAssociations(patentId: number, page: number, size: number, includeArchived: boolean): Promise<AssociationPageResponse> {
    const response = await apiClient.get<AssociationPageResponse>(`/patents/${patentId}/products`, {
      params: { page, size, includeArchived },
    });
    return response.data;
  },
  async createAssociation(productId: number, request: ProductPatentAssociationCreateRequest): Promise<ProductPatentAssociation> {
    const response = await apiClient.post<ProductPatentAssociation>(`/products/${productId}/patents`, request);
    return response.data;
  },
  async updateAssociation(id: number, request: ProductPatentAssociationUpdateRequest): Promise<ProductPatentAssociation> {
    const response = await apiClient.put<ProductPatentAssociation>(`/product-patent-associations/${id}`, request);
    return response.data;
  },
};

