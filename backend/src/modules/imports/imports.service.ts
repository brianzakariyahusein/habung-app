import { HttpStatus, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  CategoryStatus,
  HistoricalTransactionType,
  ImportRangeOption,
  ImportStatus,
  Prisma,
} from '@prisma/client';
import { ApiError, Errors } from '../../common/errors';
import { newId } from '../../common/utils/id';
import { PrismaService } from '../../prisma/prisma.service';
import { StorageService } from '../../storage/storage.service';
import { UploadedFileLike } from '../attachments/attachments.service';
import {
  detectColumnMapping,
  extractField,
  historicalMerchantNormalized,
  normalizeHistoricalType,
  parseAmountValue,
  parseCsv,
  parseFlexibleDate,
} from './csv-parser';
import { ListHistoricalQueryDto, UploadHistoricalImportDto } from './dto/imports.dto';

@Injectable()
export class ImportsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly storage: StorageService,
    private readonly config: ConfigService,
  ) {}

  async upload(userId: string, file: UploadedFileLike | undefined, dto: UploadHistoricalImportDto) {
    if (!file) throw Errors.validation('file is required (multipart field named "file")');
    const maxBytes = this.config.get<number>('uploads.maxBytes') ?? 4 * 1024 * 1024;
    if (file.size > maxBytes) {
      const limitMb = Math.max(1, Math.round(maxBytes / (1024 * 1024)));
      throw new ApiError(
        'PAYLOAD_TOO_LARGE',
        HttpStatus.PAYLOAD_TOO_LARGE,
        `Import file exceeds the ${limitMb} MB upload limit`,
      );
    }
    const fileName = file.originalname || 'import.csv';
    const lower = fileName.toLowerCase();
    if (!lower.endsWith('.csv') && file.mimetype !== 'text/csv') {
      throw Errors.validation('Only CSV files are supported in this phase');
    }
    const account = await this.prisma.account.findFirst({ where: { id: dto.accountId, userId } });
    if (!account) throw Errors.notFound('Account not found');
    const rangeOption = dto.rangeOption ?? ImportRangeOption.CUSTOM;
    const content = file.buffer.toString('utf8');
    const { headers, rows } = parseCsv(content);
    if (rows.length === 0) {
      throw Errors.validation('CSV file contains no transaction rows');
    }
    const columnMapping = detectColumnMapping(headers);
    const now = new Date();
    const rangeCutoff =
      rangeOption === ImportRangeOption.LAST_7_DAYS
        ? new Date(now.getTime() - 7 * 86_400_000)
        : rangeOption === ImportRangeOption.LAST_30_DAYS
          ? new Date(now.getTime() - 30 * 86_400_000)
          : null;

    const categories = await this.prisma.category.findMany({
      where: { status: CategoryStatus.ACTIVE, OR: [{ userId: null }, { userId }] },
    });
    const categoryByName = new Map(categories.map((category) => [category.name.toLowerCase(), category.id]));

    const validRows: Array<{
      amountMinor: bigint;
      currency: string;
      type: HistoricalTransactionType;
      occurredAt: Date;
      description: string | null;
      merchantNormalized: string | null;
      categoryId: string | null;
      rawRow: Record<string, string>;
    }> = [];
    const errors: Array<{ row: number; code: string; message: string }> = [];

    for (const row of rows) {
      const issue = (code: string, message: string) => {
        if (errors.length < 200) errors.push({ row: row.index, code, message });
      };
      const occurredAt = parseFlexibleDate(extractField(row, columnMapping, 'date'));
      if (!occurredAt) {
        issue('INVALID_DATE', 'Tanggal tidak valid; gunakan YYYY-MM-DD atau DD/MM/YYYY');
        continue;
      }
      if (occurredAt.getTime() > now.getTime() + 86_400_000) {
        issue('FUTURE_DATE', 'Tanggal berada di masa depan');
        continue;
      }
      if (rangeCutoff && occurredAt.getTime() < rangeCutoff.getTime()) {
        issue('OUT_OF_RANGE', `Tanggal di luar rentang ${rangeOption}`);
        continue;
      }
      const amountMinor = parseAmountValue(extractField(row, columnMapping, 'amount'));
      if (amountMinor === null) {
        issue('INVALID_AMOUNT', 'Nominal tidak valid atau tidak positif');
        continue;
      }
      const type = normalizeHistoricalType(extractField(row, columnMapping, 'type'));
      if (!type) {
        issue('INVALID_TYPE', 'Jenis harus INCOME/pemasukan atau EXPENSE/pengeluaran');
        continue;
      }
      const description = extractField(row, columnMapping, 'description') || null;
      const categoryName = extractField(row, columnMapping, 'category').toLowerCase();
      const categoryId = categoryName ? categoryByName.get(categoryName) ?? null : null;
      validRows.push({
        amountMinor: BigInt(amountMinor),
        currency: account.currency,
        type: type as HistoricalTransactionType,
        occurredAt,
        description,
        merchantNormalized: historicalMerchantNormalized(description),
        categoryId,
        rawRow: row.raw,
      });
    }

    const batchId = newId();
    let storageKey: string | null = null;
    if (this.storage.isConfigured()) {
      storageKey = `users/${userId}/imports/${batchId}.csv`;
      await this.storage.putObject(storageKey, file.buffer, 'text/csv');
    }
    const status =
      validRows.length === 0
        ? ImportStatus.FAILED
        : errors.length > 0
          ? ImportStatus.PREVIEW_READY
          : ImportStatus.PREVIEW_READY;

    const batch = await this.prisma.$transaction(async (tx) => {
      const created = await tx.historicalImportBatch.create({
        data: {
          id: batchId,
          userId,
          fileName,
          fileType: 'CSV',
          storageKey,
          rangeOption,
          status,
          accountId: account.id,
          rowCountTotal: rows.length,
          rowCountValid: validRows.length,
          rowCountInvalid: errors.length,
          columnMapping: columnMapping as Prisma.InputJsonValue,
          errorReport: (errors.length > 0 ? { errors } : Prisma.JsonNull) as Prisma.InputJsonValue,
          completedAt: validRows.length === 0 ? new Date() : null,
        },
      });
      if (validRows.length > 0) {
        await tx.historicalTransaction.createMany({
          data: validRows.map((row) => ({
            userId,
            importBatchId: batchId,
            accountId: account.id,
            amountMinor: row.amountMinor,
            currency: row.currency,
            type: row.type,
            occurredAt: row.occurredAt,
            description: row.description,
            merchantNormalized: row.merchantNormalized,
            categoryId: row.categoryId,
            rawRow: row.rawRow as Prisma.InputJsonValue,
          })),
        });
      }
      return created;
    });

    return {
      batch: this.present(batch),
      preview: {
        available: validRows.length > 0,
        validRows: validRows.length,
        invalidRows: errors.length,
        sampleRows: validRows.slice(0, 5).map((row) => ({
          occurredAt: row.occurredAt,
          type: row.type,
          amountMinor: row.amountMinor,
          description: row.description,
          categoryId: row.categoryId,
        })),
      },
      errors,
      isHistorical: true,
      note: 'Data historis disimpan terpisah dan tidak memengaruhi total saldo, arus kas, anggaran, atau dashboard operasional.',
    };
  }

  async get(userId: string, id: string) {
    const batch = await this.prisma.historicalImportBatch.findFirst({ where: { id, userId } });
    if (!batch) throw Errors.notFound('Import batch not found');
    return this.present(batch);
  }

  async commit(userId: string, id: string) {
    const batch = await this.prisma.historicalImportBatch.findFirst({ where: { id, userId } });
    if (!batch) throw Errors.notFound('Import batch not found');
    if (batch.status === ImportStatus.COMPLETED || batch.status === ImportStatus.PARTIAL) {
      return this.present(batch);
    }
    if (batch.status !== ImportStatus.PREVIEW_READY) {
      throw Errors.conflict(
        batch.status === ImportStatus.FAILED
          ? 'Import batch has no valid rows to commit'
          : 'Import batch is not awaiting commit',
        'IMPORT_NOT_COMMITTABLE',
      );
    }
    const invalid = batch.rowCountInvalid ?? 0;
    const valid = batch.rowCountValid ?? 0;
    if (valid === 0) throw Errors.conflict('Import batch has no valid rows to commit', 'IMPORT_EMPTY');
    const updated = await this.prisma.historicalImportBatch.update({
      where: { id },
      data: {
        status: invalid > 0 ? ImportStatus.PARTIAL : ImportStatus.COMPLETED,
        completedAt: new Date(),
      },
    });
    return {
      ...this.present(updated),
      isHistorical: true,
      note: 'Impor historis selesai. Data tetap terpisah dari operasional.',
    };
  }

  async listHistorical(userId: string, query: ListHistoricalQueryDto) {
    const limit = Math.min(Math.max(query.limit ?? 20, 1), 100);
    const where: Prisma.HistoricalTransactionWhereInput = {
      userId,
      importBatch: { status: { in: [ImportStatus.COMPLETED, ImportStatus.PARTIAL] } },
    };
    if (query.from || query.to) {
      where.occurredAt = {
        ...(query.from ? { gte: new Date(query.from) } : {}),
        ...(query.to ? { lte: new Date(query.to) } : {}),
      };
    }
    if (query.type && ['INCOME', 'EXPENSE'].includes(query.type)) {
      where.type = query.type as HistoricalTransactionType;
    }
    if (query.categoryId) where.categoryId = query.categoryId;
    if (query.accountId) where.accountId = query.accountId;
    if (query.importBatchId) where.importBatchId = query.importBatchId;

    const rows = await this.prisma.historicalTransaction.findMany({
      where,
      include: {
        category: { select: { id: true, name: true, icon: true, color: true } },
        account: { select: { id: true, name: true } },
      },
      orderBy: [{ occurredAt: 'desc' }, { createdAt: 'desc' }],
      take: limit + 1,
      ...(query.cursor ? { cursor: { id: query.cursor }, skip: 1 } : {}),
    });
    const hasMore = rows.length > limit;
    const page = hasMore ? rows.slice(0, limit) : rows;
    return {
      isHistorical: true,
      note: 'Data historis tidak pernah digabung ke total operasional, dashboard, atau anggaran.',
      data: page.map((row) => ({
        id: row.id,
        importBatchId: row.importBatchId,
        accountId: row.accountId,
        account: row.account,
        amountMinor: row.amountMinor,
        currency: row.currency,
        type: row.type,
        occurredAt: row.occurredAt,
        description: row.description,
        merchantNormalized: row.merchantNormalized,
        categoryId: row.categoryId,
        category: row.category,
        rawRow: row.rawRow,
        isHistorical: true,
        createdAt: row.createdAt,
      })),
      page: { nextCursor: hasMore ? page[page.length - 1].id : null },
    };
  }

  private present(batch: {
    id: string;
    fileName: string;
    fileType: string;
    rangeOption: ImportRangeOption;
    status: ImportStatus;
    accountId: string | null;
    rowCountTotal: number | null;
    rowCountValid: number | null;
    rowCountInvalid: number | null;
    columnMapping: Prisma.JsonValue | null;
    errorReport: Prisma.JsonValue | null;
    completedAt: Date | null;
    createdAt: Date;
  }) {
    return {
      id: batch.id,
      fileName: batch.fileName,
      fileType: batch.fileType,
      rangeOption: batch.rangeOption,
      status: batch.status,
      accountId: batch.accountId,
      rowCountTotal: batch.rowCountTotal,
      rowCountValid: batch.rowCountValid,
      rowCountInvalid: batch.rowCountInvalid,
      columnMapping: batch.columnMapping,
      errorReport: batch.errorReport,
      completedAt: batch.completedAt,
      createdAt: batch.createdAt,
    };
  }
}

// Keep ApiError imported for typed error extension points without altering public surface.
void ApiError;
void HttpStatus;
