import { HttpStatus, Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  AccountStatus,
  ExportFormat,
  ExportSource,
  ExportStatus,
  Prisma,
  TransactionStatus,
  TransactionType,
} from '@prisma/client';
import { ApiError, Errors } from '../../common/errors';
import { formatDateOnly, localDateOnly } from '../../common/utils/dates';
import { PrismaService } from '../../prisma/prisma.service';
import { StorageService } from '../../storage/storage.service';
import { CreateExportDto, ListExportsQueryDto } from './dto/exports.dto';

interface ExportFilters {
  month?: number;
  year?: number;
  accountId?: string;
  categoryId?: string;
  types?: string[];
  status?: string;
  source?: string;
  from?: string;
  to?: string;
}

@Injectable()
export class ExportsService {
  private readonly logger = new Logger(ExportsService.name);

  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
    private readonly storage: StorageService,
  ) {}

  async create(userId: string, dto: CreateExportDto) {
    const retentionDays = this.config.get<number>('exports.retentionDays') ?? 7;
    const job = await this.prisma.exportJob.create({
      data: {
        userId,
        source: dto.source,
        format: dto.format ?? ExportFormat.CSV,
        filtersJson: (dto.filters ?? undefined) as Prisma.InputJsonValue | undefined,
        status: ExportStatus.QUEUED,
        expiresAt: new Date(Date.now() + retentionDays * 86_400_000),
      },
    });
    try {
      return await this.processJob(job.id);
    } catch (error) {
      this.logger.warn(`Export ${job.id} failed: ${error instanceof Error ? error.message : 'unknown'}`);
      return this.prisma.exportJob.update({
        where: { id: job.id },
        data: { status: ExportStatus.FAILED, errorCode: error instanceof Error ? error.message.slice(0, 120) : 'EXPORT_FAILED' },
      });
    }
  }

  async processJob(jobId: string) {
    const job = await this.prisma.exportJob.findUnique({ where: { id: jobId } });
    if (!job) throw Errors.notFound('Export job not found');
    if (job.status === ExportStatus.READY) return job;
    await this.prisma.exportJob.update({
      where: { id: job.id },
      data: { status: ExportStatus.PROCESSING },
    });
    const filters = (job.filtersJson ?? {}) as ExportFilters;
    const prefs = await this.prisma.userPreference.findUnique({ where: { userId: job.userId } });
    const timeZone = prefs?.timezone ?? 'Asia/Jakarta';
    const rows = await this.fetchTransactions(job.userId, job.source, filters);
    const csv = this.toCsv(rows, timeZone);
    const storageKey = `users/${job.userId}/exports/${job.id}.csv`;
    let status: ExportStatus = ExportStatus.READY;
    let errorCode: string | null = null;
    if (this.storage.isConfigured()) {
      await this.storage.putObject(storageKey, csv, 'text/csv; charset=utf-8');
    } else {
      status = ExportStatus.FAILED;
      errorCode = 'STORAGE_NOT_CONFIGURED';
    }
    return this.prisma.exportJob.update({
      where: { id: job.id },
      data: {
        status,
        storageKey: status === ExportStatus.READY ? storageKey : null,
        rowCount: rows.length,
        errorCode,
        completedAt: new Date(),
      },
    });
  }

  async list(userId: string, query: ListExportsQueryDto) {
    const limit = Math.min(Math.max(query.limit ?? 20, 1), 100);
    const rows = await this.prisma.exportJob.findMany({
      where: {
        userId,
        ...(query.status && Object.values(ExportStatus).includes(query.status as ExportStatus)
          ? { status: query.status as ExportStatus }
          : {}),
      },
      orderBy: [{ createdAt: 'desc' }, { id: 'desc' }],
      take: limit + 1,
      ...(query.cursor ? { cursor: { id: query.cursor }, skip: 1 } : {}),
    });
    const hasMore = rows.length > limit;
    const page = hasMore ? rows.slice(0, limit) : rows;
    return {
      data: page.map((job) => this.present(job)),
      page: { nextCursor: hasMore ? page[page.length - 1].id : null },
    };
  }

  async get(userId: string, id: string) {
    const job = await this.prisma.exportJob.findFirst({ where: { id, userId } });
    if (!job) throw Errors.notFound('Export job not found');
    return this.present(job);
  }

  async downloadUrl(userId: string, id: string) {
    const job = await this.prisma.exportJob.findFirst({ where: { id, userId } });
    if (!job) throw Errors.notFound('Export job not found');
    if (job.status !== ExportStatus.READY || !job.storageKey) {
      throw Errors.conflict('Export is not ready for download', 'EXPORT_NOT_READY');
    }
    if (job.expiresAt && job.expiresAt <= new Date()) {
      throw new ApiError('EXPORT_EXPIRED', HttpStatus.GONE, 'Export file has expired and will be cleaned up');
    }
    const ttl = this.config.get<number>('exports.urlTtlSeconds') ?? 900;
    const url = await this.storage.getDownloadUrl(job.storageKey, ttl);
    if (!url) {
      throw new ApiError('STORAGE_UNAVAILABLE', HttpStatus.SERVICE_UNAVAILABLE, 'Object storage is not configured');
    }
    return {
      exportId: job.id,
      url,
      expiresAt: new Date(Date.now() + ttl * 1000),
      rowCount: job.rowCount,
      format: job.format,
    };
  }

  private async fetchTransactions(userId: string, source: ExportSource, filters: ExportFilters) {
    const where: Prisma.TransactionWhereInput = { userId };
    if (filters.accountId) where.accountId = filters.accountId;
    if (filters.categoryId) where.categoryId = filters.categoryId;
    if (filters.status && Object.values(TransactionStatus).includes(filters.status as TransactionStatus)) {
      where.status = filters.status as TransactionStatus;
    }
    if (filters.source) where.source = filters.source as Prisma.EnumTransactionSourceFilter['equals'];

    const allowedTypes: TransactionType[] = [
      TransactionType.INCOME,
      TransactionType.EXPENSE,
      TransactionType.TRANSFER_IN,
      TransactionType.TRANSFER_OUT,
    ];
    if (filters.types?.length) {
      const includeTransfer = filters.types.includes('TRANSFER');
      const selected = allowedTypes.filter(
        (type) => filters.types!.includes(type) || (includeTransfer && type.startsWith('TRANSFER')),
      );
      if (selected.length) where.type = { in: selected };
    }

    if (source === ExportSource.ACTIVITY) {
      if (filters.month || filters.year) {
        const year = filters.year ?? new Date().getFullYear();
        const month = filters.month;
        where.occurredAt = {
          gte: new Date(Date.UTC(year, month ? month - 1 : 0, 1)),
          lt: new Date(Date.UTC(year, month ? month : 12, 1)),
        };
      } else if (filters.from || filters.to) {
        where.occurredAt = {
          ...(filters.from ? { gte: new Date(filters.from) } : {}),
          ...(filters.to ? { lte: new Date(filters.to) } : {}),
        };
      }
      if (!where.status) where.status = TransactionStatus.POSTED;
    }
    return this.prisma.transaction.findMany({
      where,
      include: {
        account: { select: { name: true } },
        category: { select: { name: true } },
      },
      orderBy: [{ occurredAt: 'desc' }, { createdAt: 'desc' }],
    });
  }

  private toCsv(
    rows: Array<
      Prisma.TransactionGetPayload<{
        include: { account: { select: { name: true } }; category: { select: { name: true } } };
      }>
    >,
    timeZone: string,
  ): string {
    const header = [
      'tanggal',
      'jenis',
      'nominal',
      'mata_uang',
      'akun',
      'kategori',
      'deskripsi',
      'catatan',
      'status',
      'sumber',
    ];
    const lines = [header.join(',')];
    for (const row of rows) {
      lines.push(
        [
          formatDateOnly(localDateOnly(row.occurredAt, timeZone)),
          row.type,
          row.amountMinor.toString(),
          row.currency,
          row.account?.name ?? '',
          row.category?.name ?? '',
          row.description ?? '',
          row.notes ?? '',
          row.status,
          row.source,
        ]
          .map((value) => this.csvCell(value))
          .join(','),
      );
    }
    return `${lines.join('\r\n')}\r\n`;
  }

  private csvCell(value: string): string {
    if (/[",\r\n]/.test(value)) return `"${value.replace(/"/g, '""')}"`;
    return value;
  }

  private present(job: {
    id: string;
    source: ExportSource;
    format: ExportFormat;
    filtersJson: Prisma.JsonValue | null;
    status: ExportStatus;
    storageKey: string | null;
    rowCount: number | null;
    errorCode: string | null;
    expiresAt: Date | null;
    completedAt: Date | null;
    createdAt: Date;
  }) {
    return {
      id: job.id,
      source: job.source,
      format: job.format,
      filters: job.filtersJson,
      status: job.status,
      rowCount: job.rowCount,
      errorCode: job.errorCode,
      expiresAt: job.expiresAt,
      completedAt: job.completedAt,
      createdAt: job.createdAt,
      downloadAvailable: job.status === ExportStatus.READY && Boolean(job.storageKey),
    };
  }
}
