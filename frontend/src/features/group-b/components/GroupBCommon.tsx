import { Alert, TablePagination } from '@mui/material';
import { ErrorState, RetryButton } from '../../../components/common/ErrorState';
import { getApiErrorCode, getApiErrorMessage } from '../../../api/apiErrors';

export function groupBErrorMessage(error: unknown, entity?: 'product' | 'patent' | 'portfolio' | 'association'): string {
  const code = getApiErrorCode(error);
  if (code === 'FORBIDDEN') return 'You do not have permission for this action in your current scope. Contact an administrator if you need access.';
  if (code === 'INVALID_REQUEST') return 'The server rejected the submitted values. Check required fields, formats, and field length limits.';
  if (code === 'DATA_CONFLICT' || code === 'DUPLICATE_RESOURCE' || code === 'DUPLICATE_PRODUCT') {
    if (entity === 'product') return 'A product with this product code already exists.';
    if (entity === 'patent') return 'A patent with this jurisdiction, identifier, and record kind already exists.';
    if (entity === 'portfolio') return 'A portfolio with this name already exists.';
    if (entity === 'association') return 'This product, patent, and association type combination already exists.';
  }
  if (code === 'DUPLICATE_PATENT') return 'A patent with this jurisdiction, identifier, and record kind already exists.';
  if (code === 'INVALID_JURISDICTION') return 'The jurisdiction code is unknown or inactive. Use a jurisdiction supported by the installation.';
  if (code === 'INVALID_IDENTIFIER') return 'The identifier must contain a valid patent number.';
  if (code === 'DUPLICATE_ASSOCIATION') return 'This product, patent, and association type combination already exists.';
  if (code === 'ARCHIVED_RECORD') return 'Archived records cannot be assigned or associated.';
  return getApiErrorMessage(error);
}

export function GroupBQueryError({ error, retry }: { error: unknown; retry: () => void }) {
  return <ErrorState title="Unable to load records" message={groupBErrorMessage(error)} action={<RetryButton onRetry={retry} />} />;
}

export function GroupBMutationError({ error, entity }: { error: unknown; entity?: 'product' | 'patent' | 'portfolio' | 'association' }) {
  if (!error) return null;
  return <Alert severity="error" variant="outlined">{groupBErrorMessage(error, entity)}</Alert>;
}

export function GroupBPagination({
  count,
  page,
  rowsPerPage,
  onPageChange,
  onRowsPerPageChange,
}: {
  count: number;
  page: number;
  rowsPerPage: number;
  onPageChange: (page: number) => void;
  onRowsPerPageChange: (size: number) => void;
}) {
  return (
    <TablePagination
      component="div"
      count={count}
      page={page}
      rowsPerPage={rowsPerPage}
      onPageChange={(_event, nextPage) => onPageChange(nextPage)}
      onRowsPerPageChange={(event) => onRowsPerPageChange(Number(event.target.value))}
      rowsPerPageOptions={[10, 20, 50]}
      sx={{ borderTop: 1, borderColor: 'divider' }}
    />
  );
}

