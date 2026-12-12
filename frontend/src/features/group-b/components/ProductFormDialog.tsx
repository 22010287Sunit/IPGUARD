import { useEffect, useState } from 'react';
import { Stack, TextField } from '@mui/material';
import { FormDialog } from '../../../components/common/FormDialog';
import type { Product, ProductRequest } from '../types';
import { GroupBMutationError } from './GroupBCommon';

const emptyProduct: ProductRequest = {
  productCode: '', name: '', ingredient: '', strength: '', dosageForm: '', route: '', developmentCode: '',
};

export function ProductFormDialog({
  open,
  product,
  onClose,
  onSave,
}: {
  open: boolean;
  product: Product | null;
  onClose: () => void;
  onSave: (request: ProductRequest) => Promise<void>;
}) {
  const [values, setValues] = useState<ProductRequest>(emptyProduct);
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!open) return;
    setError(null);
    setValues(product ? {
      productCode: product.productCode,
      name: product.name,
      ingredient: product.ingredient ?? '',
      strength: product.strength ?? '',
      dosageForm: product.dosageForm ?? '',
      route: product.route ?? '',
      developmentCode: product.developmentCode ?? '',
    } : emptyProduct);
  }, [open, product]);

  const set = (key: keyof ProductRequest, value: string) => setValues((current) => ({ ...current, [key]: value }));
  const submit = async () => {
    if (!values.productCode.trim() || !values.name.trim()) {
      setError(new Error('Product code and name are required.'));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await onSave({
        productCode: values.productCode.trim(), name: values.name.trim(),
        ingredient: values.ingredient?.trim() || null, strength: values.strength?.trim() || null,
        dosageForm: values.dosageForm?.trim() || null, route: values.route?.trim() || null,
        developmentCode: values.developmentCode?.trim() || null,
      });
    } catch (saveError) {
      setError(saveError);
    } finally {
      setBusy(false);
    }
  };

  return (
    <FormDialog open={open} title={product ? 'Edit product' : 'Create product'} submitLabel={product ? 'Save changes' : 'Create product'} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
      <Stack spacing={2} sx={{ pt: 1 }}>
        <GroupBMutationError error={error} entity="product" />
        <TextField label="Product code" value={values.productCode} onChange={(event) => set('productCode', event.target.value)} required inputProps={{ maxLength: 100 }} />
        <TextField label="Product name" value={values.name} onChange={(event) => set('name', event.target.value)} required inputProps={{ maxLength: 250 }} />
        <TextField label="Ingredient" value={values.ingredient ?? ''} onChange={(event) => set('ingredient', event.target.value)} inputProps={{ maxLength: 250 }} />
        <TextField label="Strength" value={values.strength ?? ''} onChange={(event) => set('strength', event.target.value)} inputProps={{ maxLength: 100 }} />
        <TextField label="Dosage form" value={values.dosageForm ?? ''} onChange={(event) => set('dosageForm', event.target.value)} inputProps={{ maxLength: 100 }} />
        <TextField label="Route" value={values.route ?? ''} onChange={(event) => set('route', event.target.value)} inputProps={{ maxLength: 100 }} />
        <TextField label="Development code" value={values.developmentCode ?? ''} onChange={(event) => set('developmentCode', event.target.value)} inputProps={{ maxLength: 100 }} />
      </Stack>
    </FormDialog>
  );
}

