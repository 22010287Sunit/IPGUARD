import { useEffect, useState } from 'react';
import { MenuItem, Stack, TextField, Typography } from '@mui/material';
import { FormDialog } from '../../../components/common/FormDialog';
import type { Patent, PatentDescriptionRequest } from '../types';
import { useJurisdictions } from '../hooks';
import { GroupBMutationError } from './GroupBCommon';
import { GroupBSelect } from './GroupBSelect';
import { JurisdictionSelect } from './JurisdictionSelect';

type PatentFormValues = PatentDescriptionRequest & {
  jurisdictionCode: string;
  recordKind: 'APPLICATION' | 'GRANT';
  identifierDisplay: string;
};

const blank: PatentFormValues = {
  jurisdictionCode: '', recordKind: 'APPLICATION', identifierDisplay: '', title: '', applicant: '', owner: '',
  filingDate: '', publicationDate: '', grantDate: '',
};

function dateValue(value: string | null): string { return value ?? ''; }

export function PatentFormDialog({
  open,
  patent,
  onClose,
  onSave,
}: {
  open: boolean;
  patent: Patent | null;
  onClose: () => void;
  onSave: (request: PatentFormValues) => Promise<void>;
}) {
  const [values, setValues] = useState<PatentFormValues>(blank);
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);
  const jurisdictionsQuery = useJurisdictions(open && !patent);

  useEffect(() => {
    if (!open) return;
    setError(null);
    setValues(patent ? {
      jurisdictionCode: patent.jurisdictionCode, recordKind: patent.recordKind === 'GRANT' ? 'GRANT' : 'APPLICATION',
      identifierDisplay: patent.identifierDisplay, title: patent.title ?? '', applicant: patent.applicant ?? '',
      owner: patent.owner ?? '', filingDate: dateValue(patent.filingDate),
      publicationDate: dateValue(patent.publicationDate), grantDate: dateValue(patent.grantDate),
    } : blank);
  }, [open, patent]);

  const set = (key: keyof PatentFormValues, value: string) => setValues((current) => ({ ...current, [key]: value }));
  const submit = async () => {
    const validJurisdiction = jurisdictionsQuery.data?.some((jurisdiction) => jurisdiction.code === values.jurisdictionCode) ?? false;
    if ((!patent && !validJurisdiction) || (!patent && !values.identifierDisplay.trim())) {
      setError(new Error(!patent && !validJurisdiction ? 'Choose an active jurisdiction from the dropdown.' : 'Patent identifier is required.'));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await onSave({
        ...values,
        jurisdictionCode: values.jurisdictionCode,
        identifierDisplay: values.identifierDisplay.trim(),
        title: values.title?.trim() || null,
        applicant: values.applicant?.trim() || null,
        owner: values.owner?.trim() || null,
        filingDate: values.filingDate || null,
        publicationDate: values.publicationDate || null,
        grantDate: values.grantDate || null,
      });
    } catch (saveError) {
      setError(saveError);
    } finally {
      setBusy(false);
    }
  };

  return (
    <FormDialog open={open} title={patent ? 'Edit patent details' : 'Create patent record'} submitLabel={patent ? 'Save changes' : 'Create patent'} onClose={onClose} onSubmit={() => void submit()} busy={busy}>
      <Stack spacing={2} sx={{ pt: 1 }}>
        <GroupBMutationError error={error} entity="patent" />
        {patent ? (
          <Stack spacing={0.5} sx={{ p: 1.5, border: 1, borderColor: 'divider', borderRadius: 2, bgcolor: 'background.default' }}>
            <Typography variant="caption" color="text.secondary">Identity fields are read-only</Typography>
            <Typography variant="body2">{patent.jurisdictionCode} · {patent.recordKind} · {patent.identifierDisplay}</Typography>
          </Stack>
        ) : <>
          <JurisdictionSelect
            value={values.jurisdictionCode}
            jurisdictions={jurisdictionsQuery.data ?? []}
            loading={jurisdictionsQuery.isLoading}
            failed={jurisdictionsQuery.isError}
            required
            size="medium"
            onChange={(code) => { set('jurisdictionCode', code); setError(null); }}
            onRetry={() => void jurisdictionsQuery.refetch()}
          />
          <GroupBSelect label="Record kind" value={values.recordKind} onChange={(value) => set('recordKind', value)} size="medium" required>
            <MenuItem value="APPLICATION">Application</MenuItem>
            <MenuItem value="GRANT">Grant</MenuItem>
          </GroupBSelect>
          <TextField label="Patent identifier" value={values.identifierDisplay} onChange={(event) => set('identifierDisplay', event.target.value)} required inputProps={{ maxLength: 200 }} />
        </>}
        <TextField label="Title" value={values.title ?? ''} onChange={(event) => set('title', event.target.value)} inputProps={{ maxLength: 1000 }} />
        <TextField label="Applicant" value={values.applicant ?? ''} onChange={(event) => set('applicant', event.target.value)} inputProps={{ maxLength: 500 }} />
        <TextField label="Owner" value={values.owner ?? ''} onChange={(event) => set('owner', event.target.value)} inputProps={{ maxLength: 500 }} />
        <TextField type="date" label="Filing date" value={values.filingDate ?? ''} onChange={(event) => set('filingDate', event.target.value)} InputLabelProps={{ shrink: true }} />
        <TextField type="date" label="Publication date" value={values.publicationDate ?? ''} onChange={(event) => set('publicationDate', event.target.value)} InputLabelProps={{ shrink: true }} />
        <TextField type="date" label="Grant date" value={values.grantDate ?? ''} onChange={(event) => set('grantDate', event.target.value)} InputLabelProps={{ shrink: true }} />
      </Stack>
    </FormDialog>
  );
}

