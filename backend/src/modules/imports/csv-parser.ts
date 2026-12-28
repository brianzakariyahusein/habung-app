import { normalizeNumber } from '../ingestion/parser/extract';
import { normalizeMerchantKey } from '../../common/utils/merchant';

export interface CsvRow {
  index: number;
  raw: Record<string, string>;
  values: string[];
}

export function parseCsv(content: string): { headers: string[]; rows: CsvRow[] } {
  const text = content.replace(/^\uFEFF/, '').replace(/\r\n/g, '\n').replace(/\r/g, '\n');
  const lines = text.split('\n').filter((line) => line.trim().length > 0);
  if (lines.length === 0) return { headers: [], rows: [] };
  const parsed = lines.map((line) => splitCsvLine(line));
  const first = parsed[0].map((cell) => cell.trim().toLowerCase());
  const headerAliases: Record<string, string[]> = {
    date: ['tanggal', 'date', 'tanggal_transaksi', 'occurred_at', 'occurredat', 'waktu'],
    type: ['jenis', 'type', 'tipe', 'jenis_transaksi'],
    amount: ['nominal', 'amount', 'jumlah', 'amount_minor', 'nominal_minor', 'total'],
    description: ['deskripsi', 'description', 'keterangan', 'merchant', 'uraian'],
    category: ['kategori', 'category', 'category_name'],
  };
  const hasHeader = first.some((cell) =>
    Object.values(headerAliases).some((aliases) => aliases.includes(cell)),
  );
  const headers = hasHeader ? first : ['date', 'type', 'amount', 'description', 'category'];
  const bodyLines = hasHeader ? parsed.slice(1) : parsed;
  const rows: CsvRow[] = bodyLines.map((values, index) => {
    const raw: Record<string, string> = {};
    headers.forEach((header, columnIndex) => {
      raw[header] = (values[columnIndex] ?? '').trim();
    });
    return { index: index + 1, raw, values };
  });
  return { headers, rows };
}

function splitCsvLine(line: string): string[] {
  const cells: string[] = [];
  let current = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i++) {
    const char = line[i];
    if (inQuotes) {
      if (char === '"') {
        if (line[i + 1] === '"') {
          current += '"';
          i++;
        } else {
          inQuotes = false;
        }
      } else {
        current += char;
      }
    } else if (char === '"') {
      inQuotes = true;
    } else if (char === ',') {
      cells.push(current);
      current = '';
    } else {
      current += char;
    }
  }
  cells.push(current);
  return cells;
}

export function detectColumnMapping(headers: string[]): Record<string, string | null> {
  const aliases: Record<string, string[]> = {
    date: ['tanggal', 'date', 'tanggal_transaksi', 'occurred_at', 'occurredat', 'waktu'],
    type: ['jenis', 'type', 'tipe', 'jenis_transaksi'],
    amount: ['nominal', 'amount', 'jumlah', 'amount_minor', 'nominal_minor', 'total'],
    description: ['deskripsi', 'description', 'keterangan', 'merchant', 'uraian'],
    category: ['kategori', 'category', 'category_name'],
  };
  const mapping: Record<string, string | null> = {};
  for (const [target, candidates] of Object.entries(aliases)) {
    mapping[target] = headers.find((header) => candidates.includes(header)) ?? null;
  }
  return mapping;
}

export function extractField(row: CsvRow, mapping: Record<string, string | null>, field: string): string {
  const header = mapping[field];
  if (header && row.raw[header] !== undefined) return row.raw[header];
  const aliases: Record<string, string[]> = {
    date: ['tanggal', 'date', 'tanggal_transaksi', 'occurred_at', 'occurredat', 'waktu'],
    type: ['jenis', 'type', 'tipe', 'jenis_transaksi'],
    amount: ['nominal', 'amount', 'jumlah', 'amount_minor', 'nominal_minor', 'total'],
    description: ['deskripsi', 'description', 'keterangan', 'merchant', 'uraian'],
    category: ['kategori', 'category', 'category_name'],
  };
  const fallbackKey = (aliases[field] ?? []).find((key) => row.raw[key] !== undefined);
  if (fallbackKey) return row.raw[fallbackKey];
  const position: Record<string, number> = { date: 0, type: 1, amount: 2, description: 3, category: 4 };
  return row.values[position[field] ?? 0]?.trim() ?? '';
}

export function parseFlexibleDate(value: string): Date | null {
  const trimmed = value.trim();
  if (!trimmed) return null;
  const iso = /^(\d{4})-(\d{2})-(\d{2})(?:[T\s].*)?$/.exec(trimmed);
  if (iso) {
    const date = new Date(
      Date.UTC(Number(iso[1]), Number(iso[2]) - 1, Number(iso[3]), 12, 0, 0),
    );
    return Number.isNaN(date.getTime()) ? null : date;
  }
  const local = /^(\d{1,2})[/-](\d{1,2})[/-](\d{4})$/.exec(trimmed);
  if (local) {
    const date = new Date(
      Date.UTC(Number(local[3]), Number(local[2]) - 1, Number(local[1]), 12, 0, 0),
    );
    return Number.isNaN(date.getTime()) ? null : date;
  }
  const parsed = new Date(trimmed);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
}

export function parseAmountValue(value: string): number | null {
  const cleaned = value
    .replace(/rp\.?/gi, '')
    .replace(/\s+/g, '')
    .replace(/^\+/, '')
    .trim();
  if (!cleaned) return null;
  const normalized = normalizeNumber(cleaned.replace(/^-(.*)$/, '$1'));
  if (normalized === null || !Number.isFinite(normalized) || normalized <= 0) return null;
  return Math.round(normalized);
}

export function normalizeHistoricalType(value: string): 'INCOME' | 'EXPENSE' | null {
  const normalized = value.trim().toLowerCase();
  if (['income', 'pemasukan', 'masuk', 'kredit', 'credit', 'in'].includes(normalized)) return 'INCOME';
  if (['expense', 'pengeluaran', 'keluar', 'debit', 'out'].includes(normalized)) return 'EXPENSE';
  return null;
}

export function historicalMerchantNormalized(description: string | null): string | null {
  if (!description) return null;
  const key = normalizeMerchantKey(description);
  return key === 'unknown' ? null : key;
}
