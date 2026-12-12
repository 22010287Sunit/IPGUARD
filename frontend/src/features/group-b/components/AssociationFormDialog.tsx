import { useEffect, useState } from 'react';
import { Autocomplete, Stack, TextField, Typography } from '@mui/material';
import { FormDialog } from '../../../components/common/FormDialog';
import { SearchField } from '../../../components/common/SearchField';
import { useDebouncedValue, usePatents, useProducts } from '../hooks';
import type {
  Patent,
  Product,
  ProductPatentAssociation,
  ProductPatentAssociationCreateRequest,
  ProductPatentAssociationUpdateRequest,
} from '../types';
import { GroupBMutationError, GroupBPagination } from './GroupBCommon';

export type AssociationSavePayload =
  | { kind: 'create'; productId: number; request: ProductPatentAssociationCreateRequest }
  | { kind: 'update'; id: number; request: ProductPatentAssociationUpdateRequest };

export function AssociationFormDialog({
  open,
  productId,
  patentId,
  association = null,
  onClose,
  onSave,
}: {
  open: boolean;
  productId?: number;
  patentId?: number;
  association?: ProductPatentAssociation | null;
  onClose: () => void;
  onSave: (payload: AssociationSavePayload) => Promise<void>;
}) {
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const patentResults = usePatents({
    page, size, search: debouncedSearch, includeArchived: false, jurisdictionCode: '', recordKind: '',
  }, open && !association && productId !== undefined);
  const productResults = useProducts({
    page, size, search: debouncedSearch, includeArchived: false,
  }, open && !association && patentId !== undefined);
  const [selectedPatent, setSelectedPatent] = useState<Patent | null>(null);
  const [selectedProduct, setSelectedProduct] = useState<Product | null>(null);
  const [associationType, setAssociationType] = useState('');
  const [rationale, setRationale] = useState('');
  const [sourceReferenceId, setSourceReferenceId] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => setPage(0), [debouncedSearch]);

  useEffect(() => {
    if (!open) return;
    setSearch('');
    setPage(0);
    setError(null);
    setSelectedPatent(null);
    setSelectedProduct(null);
    setAssociationType(association?.associationType ?? '');
    setRationale(association?.rationale ?? '');
    setSourceReferenceId(association?.sourceReference?.id?.toString() ?? '');
  }, [open, association]);

  const submit = async () => {
    const parsedSourceId = sourceReferenceId.trim() ? Number(sourceReferenceId) : null;
    if (parsedSourceId !== null && (!Number.isInteger(parsedSourceId) || parsedSourceId <= 0)) {
      setError(new Error('Source reference ID must be a positive whole number.'));
      return;
    }
    if (!association && !associationType.trim()) {
      setError(new Error('Association type is required.'));
      return;
    }
    if (!association && productId !== undefined && !selectedPatent) {
      setError(new Error('Choose a patent from the search results.'));
      return;
    }
    if (!association && patentId !== undefined && !selectedProduct) {
      setError(new Error('Choose a product from the search results.'));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      if (association) {
        await onSave({ kind: 'update', id: association.id, request: {
          rationale: rationale.trim() || null,
          sourceReferenceId: parsedSourceId,
        } });
      } else if (productId !== undefined && selectedPatent) {
        await onSave({ kind: 'create', productId, request: {
          patentId: selectedPatent.id,
          associationType: associationType.trim(),
          rationale: rationale.trim() || null,
          sourceReferenceId: parsedSourceId,
        } });
      } else if (patentId !== undefined && selectedProduct) {
        await onSave({ kind: 'create', productId: selectedProduct.id, request: {
          patentId,
          associationType: associationType.trim(),
          rationale: rationale.trim() || null,
          sourceReferenceId: parsedSourceId,
        } });
      }
    } catch (saveError) {
      setError(saveError);
    } finally {
      setBusy(false);
    }
  };

  const availablePatents = patentResults.data?.content ?? [];
  const availableProducts = productResults.data?.content ?? [];
  const selectedLabel = selectedPatent
    ? `${selectedPatent.jurisdictionCode} · ${selectedPatent.recordKind} · ${selectedPatent.identifierDisplay}`
    : '';

  return (
    <FormDialog open={open} title={association ? 'Edit product–patent association' : 'Create product–patent association'} submitLabel={association ? 'Save changes' : 'Create association'} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
      <Stack spacing={2} sx={{ pt: 1 }}>
        <GroupBMutationError error={error} entity="association" />
        {!association && productId !== undefined && <>
          <Typography variant="body2" color="text.secondary">Search patents. Results come from the server.</Typography>
          <SearchField value={search} onChange={setSearch} placeholder="Search patents" fullWidth />
          <Autocomplete
            options={selectedPatent ? [selectedPatent, ...availablePatents.filter((item) => item.id !== selectedPatent.id)] : availablePatents}
            value={selectedPatent}
            filterOptions={(options) => options}
            isOptionEqualToValue={(option, value) => option.id === value.id}
            getOptionLabel={(option) => `${option.jurisdictionCode} · ${option.recordKind} · ${option.identifierDisplay}`}
            onChange={(_event, value) => setSelectedPatent(value)}
            loading={patentResults.isFetching}
            renderInput={(params) => <TextField {...params} label="Patent" required />}
            noOptionsText={debouncedSearch ? 'No patents found' : 'Search for a patent'}
          />
          {patentResults.data && <GroupBPagination count={patentResults.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />}
        </>}
        {!association && patentId !== undefined && <>
          <Typography variant="body2" color="text.secondary">Search products. Results come from the server.</Typography>
          <SearchField value={search} onChange={setSearch} placeholder="Search products" fullWidth />
          <Autocomplete
            options={selectedProduct ? [selectedProduct, ...availableProducts.filter((item) => item.id !== selectedProduct.id)] : availableProducts}
            value={selectedProduct}
            filterOptions={(options) => options}
            isOptionEqualToValue={(option, value) => option.id === value.id}
            getOptionLabel={(option) => `${option.productCode} · ${option.name}`}
            onChange={(_event, value) => setSelectedProduct(value)}
            loading={productResults.isFetching}
            renderInput={(params) => <TextField {...params} label="Product" required />}
            noOptionsText={debouncedSearch ? 'No products found' : 'Search for a product'}
          />
          {productResults.data && <GroupBPagination count={productResults.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />}
        </>}
        {association && <Typography variant="body2" color="text.secondary">{association.productCode} · {association.productName} ↔ {selectedLabel || `${association.jurisdictionCode} · ${association.recordKind} · ${association.identifierDisplay}`}</Typography>}
        {!association && <TextField label="Association type" value={associationType} onChange={(event) => setAssociationType(event.target.value)} required inputProps={{ maxLength: 40 }} helperText="Enter the relationship type used by your organization." />}
        <TextField label="Rationale" value={rationale} onChange={(event) => setRationale(event.target.value)} multiline minRows={3} />
        <TextField
          label="Source reference ID"
          value={sourceReferenceId}
          onChange={(event) => setSourceReferenceId(event.target.value)}
          type="number"
          inputProps={{ min: 1, step: 1 }}
          helperText="Optional. The API accepts an existing source reference ID but does not expose a searchable source reference list."
        />
      </Stack>
    </FormDialog>
  );
}

