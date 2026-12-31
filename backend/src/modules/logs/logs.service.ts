import { Injectable, Logger } from '@nestjs/common';
import { Prisma } from '@prisma/client';
import { PrismaService } from '../../prisma/prisma.service';

export type LogLevel = 'SUCCESS' | 'WARNING' | 'ERROR';

export interface LogEntry {
  level: LogLevel;
  category: string;
  action: string;
  message: string;
  userId?: string | null;
  statusCode?: number | null;
  durationMs?: number | null;
  meta?: Record<string, unknown> | null;
}

export interface LogQuery {
  level?: string;
  category?: string;
  limit?: number;
  q?: string;
}

@Injectable()
export class LogsService {
  private static readonly RETENTION_DAYS = 30;
  private readonly logger = new Logger(LogsService.name);

  constructor(private readonly prisma: PrismaService) {}

  /** Best-effort persistence: logging must never break the request being logged. */
  async record(entry: LogEntry): Promise<void> {
    try {
      await this.prisma.appLog.create({
        data: {
          level: entry.level,
          category: entry.category.toUpperCase().slice(0, 40),
          action: entry.action.slice(0, 160),
          message: entry.message.slice(0, 2000),
          userId: entry.userId ?? null,
          statusCode: entry.statusCode ?? null,
          durationMs: entry.durationMs ?? null,
          meta: (entry.meta ?? undefined) as Prisma.InputJsonValue | undefined,
        },
      });
    } catch (error) {
      this.logger.warn(
        `Failed to persist app log: ${error instanceof Error ? error.message : 'unknown error'}`,
      );
    }
  }

  async list(query: LogQuery) {
    await this.prisma.appLog.deleteMany({
      where: {
        createdAt: {
          lt: new Date(Date.now() - LogsService.RETENTION_DAYS * 86_400_000),
        },
      },
    });
    const limit = Math.min(Math.max(query.limit ?? 100, 1), 300);
    const where: Prisma.AppLogWhereInput = {};
    if (query.level && query.level !== 'ALL') {
      const level = query.level.toUpperCase();
      if (['SUCCESS', 'WARNING', 'ERROR'].includes(level)) {
        where.level = level as LogLevel;
      }
    }
    if (query.category && query.category !== 'ALL') {
      where.category = query.category.toUpperCase();
    }
    if (query.q?.trim()) {
      const q = query.q.trim();
      where.OR = [
        { message: { contains: q, mode: 'insensitive' } },
        { action: { contains: q, mode: 'insensitive' } },
        { category: { contains: q, mode: 'insensitive' } },
      ];
    }
    const [rows, total, grouped] = await Promise.all([
      this.prisma.appLog.findMany({ where, orderBy: { createdAt: 'desc' }, take: limit }),
      this.prisma.appLog.count({ where }),
      this.prisma.appLog.groupBy({ by: ['level'], _count: { _all: true } }),
    ]);
    const counts: Record<string, number> = { SUCCESS: 0, WARNING: 0, ERROR: 0 };
    for (const item of grouped) counts[item.level] = item._count._all;
    return {
      data: rows.map((row) => ({
        id: row.id,
        level: row.level,
        category: row.category,
        action: row.action,
        message: row.message,
        userId: row.userId,
        statusCode: row.statusCode,
        durationMs: row.durationMs,
        meta: row.meta,
        createdAt: row.createdAt,
      })),
      total,
      counts,
      limit,
    };
  }
}
