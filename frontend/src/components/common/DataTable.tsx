import { Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Typography } from '@mui/material';
import type { ReactNode } from 'react';

export interface DataColumn<T> {
  key: string;
  header: string;
  render: (row: T) => ReactNode;
  align?: 'left' | 'center' | 'right';
}

interface DataTableProps<T> {
  columns: DataColumn<T>[];
  rows: T[];
  getRowId: (row: T) => string | number;
  emptyMessage?: string;
}

export function DataTable<T>({ columns, rows, getRowId, emptyMessage = 'No records to display.' }: DataTableProps<T>) {
  return (
    <TableContainer component={Paper} variant="outlined" sx={{ borderRadius: 3, bgcolor: 'background.paper', borderColor: 'divider' }}>
      <Table size="small">
        <TableHead>
          <TableRow>
            {columns.map((column) => <TableCell key={column.key} align={column.align} sx={{ fontWeight: 600 }}>{column.header}</TableCell>)}
          </TableRow>
        </TableHead>
        <TableBody>
          {rows.length === 0 ? (
            <TableRow><TableCell colSpan={Math.max(columns.length, 1)}><Typography color="text.secondary" align="center" py={2}>{emptyMessage}</Typography></TableCell></TableRow>
          ) : rows.map((row) => (
            <TableRow hover key={getRowId(row)}>
              {columns.map((column) => <TableCell key={column.key} align={column.align}>{column.render(row)}</TableCell>)}
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  );
}
