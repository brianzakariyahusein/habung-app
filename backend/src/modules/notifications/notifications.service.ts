import { Injectable } from '@nestjs/common';
import { Prisma } from '@prisma/client';
import { Errors } from '../../common/errors';
import { PrismaService } from '../../prisma/prisma.service';

@Injectable()
export class NotificationsService {
  constructor(private readonly prisma: PrismaService) {}

  async list(userId: string, query: { unreadOnly?: string; cursor?: string; limit?: number }) {
    const limit = Math.min(Math.max(query.limit ?? 20, 1), 100);
    const where: Prisma.NotificationWhereInput = {
      userId,
      ...(query.unreadOnly === 'true' || query.unreadOnly === '1' ? { readAt: null } : {}),
    };
    const rows = await this.prisma.notification.findMany({
      where,
      orderBy: [{ createdAt: 'desc' }, { id: 'desc' }],
      take: limit + 1,
      ...(query.cursor ? { cursor: { id: query.cursor }, skip: 1 } : {}),
    });
    const hasMore = rows.length > limit;
    const page = hasMore ? rows.slice(0, limit) : rows;
    return {
      data: page.map((row) => this.present(row)),
      page: { nextCursor: hasMore ? page[page.length - 1].id : null },
    };
  }

  async unreadCount(userId: string) {
    const unreadCount = await this.prisma.notification.count({ where: { userId, readAt: null } });
    return { unreadCount };
  }

  async markRead(userId: string, id: string) {
    const notification = await this.prisma.notification.findFirst({ where: { id, userId } });
    if (!notification) throw Errors.notFound('Notification not found');
    const updated =
      notification.readAt === null
        ? await this.prisma.notification.update({ where: { id }, data: { readAt: new Date() } })
        : notification;
    return this.present(updated);
  }

  async markAllRead(userId: string) {
    const result = await this.prisma.notification.updateMany({
      where: { userId, readAt: null },
      data: { readAt: new Date() },
    });
    return { updatedCount: result.count, success: true };
  }

  async create(
    userId: string,
    input: { type: Prisma.NotificationCreateInput['type']; title: string; body: string; data?: Record<string, unknown> },
  ) {
    const notification = await this.prisma.notification.create({
      data: {
        userId,
        type: input.type,
        title: input.title,
        body: input.body,
        dataJson: input.data ? (input.data as Prisma.InputJsonValue) : undefined,
      },
    });
    return this.present(notification);
  }

  private present(row: {
    id: string;
    type: string;
    title: string;
    body: string;
    dataJson: Prisma.JsonValue | null;
    readAt: Date | null;
    createdAt: Date;
  }) {
    return {
      id: row.id,
      type: row.type,
      title: row.title,
      body: row.body,
      data: row.dataJson,
      read: row.readAt !== null,
      readAt: row.readAt,
      createdAt: row.createdAt,
    };
  }
}
