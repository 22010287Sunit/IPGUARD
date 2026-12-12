import { useEffect, useState } from 'react';
import { Stack, TextField } from '@mui/material';
import { FormDialog } from '../../../components/common/FormDialog';
import { GroupBMutationError } from './GroupBCommon';

export function PortfolioFormDialog({
  open,
  onClose,
  onSave,
}: {
  open: boolean;
  onClose: () => void;
  onSave: (request: { name: string; description: string | null }) => Promise<void>;
}) {
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [error, setError] = useState<unknown>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (open) { setName(''); setDescription(''); setError(null); }
  }, [open]);

  const submit = async () => {
    if (!name.trim()) { setError(new Error('Portfolio name is required.')); return; }
    setBusy(true);
    setError(null);
    try {
      await onSave({ name: name.trim(), description: description.trim() || null });
    } catch (saveError) {
      setError(saveError);
    } finally {
      setBusy(false);
    }
  };

  return (
    <FormDialog open={open} title="Create portfolio" submitLabel="Create portfolio" onClose={onClose} onSubmit={() => void submit()} busy={busy}>
      <Stack spacing={2} sx={{ pt: 1 }}>
        <GroupBMutationError error={error} entity="portfolio" />
        <TextField label="Portfolio name" value={name} onChange={(event) => setName(event.target.value)} required inputProps={{ maxLength: 200 }} />
        <TextField label="Description" value={description} onChange={(event) => setDescription(event.target.value)} multiline minRows={3} />
      </Stack>
    </FormDialog>
  );
}

