import { Injectable } from '@nestjs/common';
import { Prisma } from '@prisma/client';
import { createHash } from 'node:crypto';
import { PrismaService } from '../prisma/prisma.service';
import { Errors } from './errors';

@Injectable()
export class IdempotencyService {
  constructor(private readonly prisma: PrismaService) {}

  async run<T>(
    userId: string,
    key: string | undefined,
    method: string,
    path: string,
    body: unknown,
    execute: () => Promise<T>,
  ): Promise<T> {
    if (!key) return execute();

    const requestHash = createHash('sha256')
      .update(`${method.toUpperCase()} ${path} ${JSON.stringify(body ?? null)}`)
      .digest('hex');
    const now = new Date();
    const existing = await this.prisma.idempotencyKey.findUnique({
      where: { userId_key: { userId, key } },
    });

    if (existing) {
      if (existing.expiresAt <= now) {
        await this.prisma.idempotencyKey.delete({ where: { id: existing.id } }).catch(() => undefined);
      } else {
        if (existing.requestHash !== requestHash) {
          throw Errors.conflict('Idempotency key was already used with a different request', 'IDEMPOTENCY_CONFLICT');
        }
        if (existing.statusCode === null || existing.responseJson === null) {
          throw Errors.conflict('Request with this idempotency key is still being processed', 'IDEMPOTENCY_IN_PROGRESS');
        }
        return existing.responseJson as T;
      }
    }

    const expiresAt = new Date(now.getTime() + 24 * 60 * 60 * 1000);
    try {
      await this.prisma.idempotencyKey.create({
        data: { userId, key, method, path, requestHash, expiresAt },
      });
    } catch (error) {
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') {
        throw Errors.conflict('Request with this idempotency key is still being processed', 'IDEMPOTENCY_IN_PROGRESS');
      }
      throw error;
    }

    try {
      const result = await execute();
      const serializable = JSON.parse(
        JSON.stringify(result, (_key, value) =>
          typeof value === 'bigint'
            ? value <= BigInt(Number.MAX_SAFE_INTEGER) && value >= BigInt(Number.MIN_SAFE_INTEGER)
              ? Number(value)
              : value.toString()
            : value,
        ),
      ) as Prisma.InputJsonValue;
      await this.prisma.idempotencyKey.update({
        where: { userId_key: { userId, key } },
        data: { statusCode: 200, responseJson: serializable },
      });
      return result;
    } catch (error) {
      await this.prisma.idempotencyKey.delete({ where: { userId_key: { userId, key } } }).catch(() => undefined);
      throw error;
    }
  }
}
