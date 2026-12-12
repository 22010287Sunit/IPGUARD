import { useEffect, useState } from 'react';
import { Autocomplete, Stack, TextField, Typography } from '@mui/material';
import { FormDialog } from '../../../components/common/FormDialog';
import { SearchField } from '../../../components/common/SearchField';
import { useDebouncedValue, usePatents, useProducts } from '../hooks';
import type { Patent, Product } from '../types';
import { GroupBMutationError, GroupBPagination, GroupBQueryError } from './GroupBCommon';

export function PortfolioAssignmentDialog({
  open,
  kind,
  existingIds,
  onClose,
  onAssign,
}: {
  open: boolean;
  kind: 'product' | 'patent';
  existingIds: number[];
  onClose: () => void;
  onAssign: (recordId: number) => Promise<void>;
}) {
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const productResults = useProducts({ page, size, search: debouncedSearch, includeArchived: false }, open && kind === 'product');
  const patentResults = usePatents({ page, size, search: debouncedSearch, includeArchived: false, jurisdictionCode: '', recordKind: '' }, open && kind === 'patent');
  const [selectedProduct, setSelectedProduct] = useState<Product | null>(null);
  const [selectedPatent, setSelectedPatent] = useState<Patent | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => setPage(0), [debouncedSearch]);

  useEffect(() => {
    if (!open) return;
    setSearch(''); setPage(0); setSelectedProduct(null); setSelectedPatent(null); setError(null);
  }, [open, kind]);

  const products = (productResults.data?.content ?? []).filter((product) => !existingIds.includes(product.id));
  const patents = (patentResults.data?.content ?? []).filter((patent) => !existingIds.includes(patent.id));
  const failed = kind === 'product' ? productResults.isError : patentResults.isError;
  const queryError = kind === 'product' ? productResults.error : patentResults.error;
  const refetch = kind === 'product' ? productResults.refetch : patentResults.refetch;

  const submit = async () => {
    const selectedId = kind === 'product' ? selectedProduct?.id : selectedPatent?.id;
    if (!selectedId) { setError(new Error(`Choose a ${kind} from the search results.`)); return; }
    setBusy(true); setError(null);
    try { await onAssign(selectedId); }
    catch (assignError) { setError(assignError); }
    finally { setBusy(false); }
  };

  return (
    <FormDialog open={open} title={`Add ${kind} to portfolio`} submitLabel={`Add ${kind}`} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
      <Stack spacing={2} sx={{ pt: 1 }}>
        <GroupBMutationError error={error} />
        {failed && <GroupBQueryError error={queryError} retry={() => void refetch()} />}
        <Typography variant="body2" color="text.secondary">Search the existing {kind} records. Search is handled by the server.</Typography>
        <SearchField value={search} onChange={setSearch} placeholder={`Search ${kind}s`} fullWidth />
        {kind === 'product' ? <Autocomplete
          options={selectedProduct ? [selectedProduct, ...products.filter((item) => item.id !== selectedProduct.id)] : products}
          value={selectedProduct}
          filterOptions={(options) => options}
          isOptionEqualToValue={(option, value) => option.id === value.id}
          getOptionLabel={(option) => `${option.productCode} · ${option.name}`}
          onChange={(_event, value) => setSelectedProduct(value)}
          loading={productResults.isFetching}
          renderInput={(params) => <TextField {...params} label="Product" required />}
          noOptionsText={debouncedSearch ? 'No available products found' : 'Search for a product'}
        /> : <Autocomplete
          options={selectedPatent ? [selectedPatent, ...patents.filter((item) => item.id !== selectedPatent.id)] : patents}
          value={selectedPatent}
          filterOptions={(options) => options}
          isOptionEqualToValue={(option, value) => option.id === value.id}
          getOptionLabel={(option) => `${option.jurisdictionCode} · ${option.recordKind} · ${option.identifierDisplay}`}
          onChange={(_event, value) => setSelectedPatent(value)}
          loading={patentResults.isFetching}
          renderInput={(params) => <TextField {...params} label="Patent" required />}
          noOptionsText={debouncedSearch ? 'No available patents found' : 'Search for a patent'}
        />}
        {kind === 'product' && productResults.data && <GroupBPagination count={productResults.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />}
        {kind === 'patent' && patentResults.data && <GroupBPagination count={patentResults.data.totalElements} page={page} rowsPerPage={size} onPageChange={setPage} onRowsPerPageChange={(next) => { setSize(next); setPage(0); }} />}
      </Stack>
    </FormDialog>
  );
}

