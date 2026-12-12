import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { groupBApi, type ListParams, type PatentListParams } from './api';
import type { ProductPatentAssociationCreateRequest, ProductPatentAssociationUpdateRequest, ProductRequest } from './types';

export const groupBKeys = {
  jurisdictions: ['jurisdictions'] as const,
  products: ['products'] as const,
  product: (id: number) => ['products', 'detail', id] as const,
  portfolios: ['portfolios'] as const,
  portfolio: (id: number) => ['portfolios', 'detail', id] as const,
  patents: ['patents'] as const,
  patent: (id: number) => ['patents', 'detail', id] as const,
  currentStatus: (id: number) => ['patents', 'current-status', id] as const,
  productAssociations: (id: number) => ['products', id, 'patents'] as const,
  patentAssociations: (id: number) => ['patents', id, 'products'] as const,
};

export function useDebouncedValue<T>(value: T, delay = 300): T {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delay);
    return () => window.clearTimeout(timer);
  }, [value, delay]);
  return debounced;
}

export function useJurisdictions(enabled = true) {
  return useQuery({
    queryKey: groupBKeys.jurisdictions,
    queryFn: () => groupBApi.jurisdictions(),
    enabled,
    staleTime: 5 * 60 * 1000,
  });
}

export function useProducts(params: ListParams, enabled = true) {
  return useQuery({ queryKey: [...groupBKeys.products, params], queryFn: () => groupBApi.products(params), enabled });
}
export function useProduct(id: number) {
  return useQuery({ queryKey: groupBKeys.product(id), queryFn: () => groupBApi.product(id), enabled: Number.isSafeInteger(id) && id > 0 });
}
export function usePortfolios(params: ListParams) {
  return useQuery({ queryKey: [...groupBKeys.portfolios, params], queryFn: () => groupBApi.portfolios(params) });
}
export function usePortfolio(id: number) {
  return useQuery({ queryKey: groupBKeys.portfolio(id), queryFn: () => groupBApi.portfolio(id), enabled: Number.isSafeInteger(id) && id > 0 });
}
export function usePatents(params: PatentListParams, enabled = true) {
  return useQuery({ queryKey: [...groupBKeys.patents, params], queryFn: () => groupBApi.patents(params), enabled });
}
export function usePatent(id: number) {
  return useQuery({ queryKey: groupBKeys.patent(id), queryFn: () => groupBApi.patent(id), enabled: Number.isSafeInteger(id) && id > 0 });
}
export function useCurrentPatentStatus(id: number) {
  return useQuery({ queryKey: groupBKeys.currentStatus(id), queryFn: () => groupBApi.currentPatentStatus(id), enabled: Number.isSafeInteger(id) && id > 0 });
}
export function useProductAssociations(productId: number, page: number, size: number, includeArchived: boolean) {
  return useQuery({
    queryKey: [...groupBKeys.productAssociations(productId), page, size, includeArchived],
    queryFn: () => groupBApi.productAssociations(productId, page, size, includeArchived),
    enabled: Number.isSafeInteger(productId) && productId > 0,
  });
}
export function usePatentAssociations(patentId: number, page: number, size: number, includeArchived: boolean) {
  return useQuery({
    queryKey: [...groupBKeys.patentAssociations(patentId), page, size, includeArchived],
    queryFn: () => groupBApi.patentAssociations(patentId, page, size, includeArchived),
    enabled: Number.isSafeInteger(patentId) && patentId > 0,
  });
}

export function useGroupBMutations() {
  const client = useQueryClient();
  const refreshProducts = () => client.invalidateQueries({ queryKey: groupBKeys.products });
  const refreshPortfolios = () => client.invalidateQueries({ queryKey: groupBKeys.portfolios });
  const refreshPatents = () => client.invalidateQueries({ queryKey: groupBKeys.patents });
  const refreshProduct = (id: number) => client.invalidateQueries({ queryKey: groupBKeys.product(id) });
  const refreshPortfolio = (id: number) => client.invalidateQueries({ queryKey: groupBKeys.portfolio(id) });
  const refreshPatent = (id: number) => client.invalidateQueries({ queryKey: groupBKeys.patent(id) });
  const refreshProductAssociations = (id: number) => client.invalidateQueries({ queryKey: groupBKeys.productAssociations(id) });
  const refreshPatentAssociations = (id: number) => client.invalidateQueries({ queryKey: groupBKeys.patentAssociations(id) });
  const refreshPortfolioRelated = (portfolioId: number) => {
    void refreshPortfolio(portfolioId);
    void refreshProducts();
    void refreshPatents();
  };

  return {
    createProduct: useMutation({ mutationFn: (request: ProductRequest) => groupBApi.createProduct(request), onSuccess: refreshProducts }),
    updateProduct: useMutation({
      mutationFn: ({ id, request }: { id: number; request: ProductRequest }) => groupBApi.updateProduct(id, request),
      onSuccess: (_data, variables) => {
        void refreshProducts(); void refreshProduct(variables.id); void refreshProductAssociations(variables.id);
        void refreshPortfolios(); void refreshPatents();
      },
    }),
    archiveProduct: useMutation({
      mutationFn: (id: number) => groupBApi.archiveProduct(id),
      onSuccess: (_data, id) => {
        void refreshProducts(); void refreshProduct(id); void refreshProductAssociations(id);
        void refreshPortfolios(); void refreshPatents();
      },
    }),
    createPortfolio: useMutation({ mutationFn: (request: { name: string; description: string | null }) => groupBApi.createPortfolio(request), onSuccess: refreshPortfolios }),
    archivePortfolio: useMutation({
      mutationFn: (id: number) => groupBApi.archivePortfolio(id),
      onSuccess: (_data, id) => { void refreshPortfolios(); void refreshPortfolio(id); void refreshProducts(); void refreshPatents(); },
    }),
    assignProduct: useMutation({
      mutationFn: ({ portfolioId, productId }: { portfolioId: number; productId: number }) => groupBApi.assignProduct(portfolioId, productId),
      onSuccess: (_data, variables) => refreshPortfolioRelated(variables.portfolioId),
    }),
    removeProduct: useMutation({
      mutationFn: ({ portfolioId, productId }: { portfolioId: number; productId: number }) => groupBApi.removeProduct(portfolioId, productId),
      onSuccess: (_data, variables) => refreshPortfolioRelated(variables.portfolioId),
    }),
    assignPatent: useMutation({
      mutationFn: ({ portfolioId, patentId }: { portfolioId: number; patentId: number }) => groupBApi.assignPatent(portfolioId, patentId),
      onSuccess: (_data, variables) => refreshPortfolioRelated(variables.portfolioId),
    }),
    removePatent: useMutation({
      mutationFn: ({ portfolioId, patentId }: { portfolioId: number; patentId: number }) => groupBApi.removePatent(portfolioId, patentId),
      onSuccess: (_data, variables) => refreshPortfolioRelated(variables.portfolioId),
    }),
    createPatent: useMutation({ mutationFn: (request: Parameters<typeof groupBApi.createPatent>[0]) => groupBApi.createPatent(request), onSuccess: refreshPatents }),
    updatePatent: useMutation({
      mutationFn: ({ id, request }: { id: number; request: Parameters<typeof groupBApi.updatePatent>[1] }) => groupBApi.updatePatent(id, request),
      onSuccess: (_data, variables) => {
        void refreshPatents(); void refreshPatent(variables.id); void refreshPatentAssociations(variables.id);
        void refreshPortfolios(); void refreshProducts();
      },
    }),
    archivePatent: useMutation({
      mutationFn: (id: number) => groupBApi.archivePatent(id),
      onSuccess: (_data, id) => {
        void refreshPatents(); void refreshPatent(id); void refreshPatentAssociations(id);
        void refreshPortfolios(); void refreshProducts();
      },
    }),
    createAssociation: useMutation({
      mutationFn: ({ productId, request }: { productId: number; request: ProductPatentAssociationCreateRequest }) => groupBApi.createAssociation(productId, request),
      onSuccess: (_data, variables) => {
        void refreshProductAssociations(variables.productId);
        void refreshPatentAssociations(variables.request.patentId);
        void refreshProduct(variables.productId);
        void refreshPatent(variables.request.patentId);
      },
    }),
    updateAssociation: useMutation({
      mutationFn: ({ id, request }: { id: number; request: ProductPatentAssociationUpdateRequest }) => groupBApi.updateAssociation(id, request),
      onSuccess: (data) => {
        void refreshProductAssociations(data.productId);
        void refreshPatentAssociations(data.patentId);
        void refreshProduct(data.productId);
        void refreshPatent(data.patentId);
      },
    }),
  };
}

export function canEditGroupB(roles: string[]): boolean {
  return roles.some((role) => ['ADMIN', 'IP_MANAGER', 'IP_ANALYST', 'LEGAL_REVIEWER', 'COUNSEL'].includes(role));
}

