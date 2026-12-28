import {
  Controller,
  Headers,
  HttpCode,
  HttpStatus,
  Logger,
  Post,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { createHash, randomUUID, timingSafeEqual } from 'node:crypto';
import { ApiError } from '../../common/errors';
import { RedisService } from '../../redis/redis.service';
import { IntegrationsService } from '../integrations/integrations.service';

function secretsMatch(provided: string, expected: string): boolean {
  const left = createHash('sha256').update(provided).digest();
  const right = createHash('sha256').update(expected).digest();
  return provided.length === expected.length && timingSafeEqual(left, right);
}

/**
 * Machine-to-machine endpoints used by external schedulers (Supabase pg_cron +
 * pg_net on the Vercel deployment). They are protected by CRON_SECRET and are
 * intentionally not part of the public OpenAPI/Postman contract.
 */
@Controller('internal')
export class InternalController {
  private readonly logger = new Logger(InternalController.name);

  constructor(
    private readonly config: ConfigService,
    private readonly integrations: IntegrationsService,
    private readonly redis: RedisService,
  ) {}

  @Post('gmail-sync')
  @HttpCode(HttpStatus.OK)
  async gmailSync(@Headers('x-cron-secret') providedSecret?: string) {
    const expectedSecret = this.config.get<string>('cron.secret') ?? '';
    if (!expectedSecret) {
      throw new ApiError(
        'CRON_NOT_CONFIGURED',
        HttpStatus.SERVICE_UNAVAILABLE,
        'CRON_SECRET is not configured on the server',
      );
    }
    if (!providedSecret || !secretsMatch(providedSecret, expectedSecret)) {
      throw new ApiError('UNAUTHORIZED', HttpStatus.UNAUTHORIZED, 'Invalid cron secret');
    }

    const lockKey = 'habung:lock:internal:gmail-sync';
    const lockValue = randomUUID();
    const client = this.redis.getClient();
    let acquired = true;
    try {
      const result = await client.set(lockKey, lockValue, 'EX', 290, 'NX');
      acquired = result === 'OK';
    } catch {
      // Redis outage should not stop Gmail sync; the endpoint still requires CRON_SECRET.
      acquired = true;
    }
    if (!acquired) {
      return { ok: true, skipped: true, reason: 'GMAIL_SYNC_IN_PROGRESS' };
    }

    const startedAt = Date.now();
    try {
      const results = await this.integrations.syncAllConnectedGmail();
      const failed = results.filter((item) => !item.ok).length;
      const ingested = results.reduce((total, item) => total + (item.ingested ?? 0), 0);
      const summary = {
        ok: true,
        skipped: false,
        integrations: results.length,
        succeeded: results.length - failed,
        failed,
        ingested,
        durationMs: Date.now() - startedAt,
      };
      this.logger.log(
        `Gmail sync via cron: ${summary.integrations} integration(s), ${summary.ingested} new email(s), ${summary.failed} failed`,
      );
      return summary;
    } finally {
      try {
        await client.eval(
          "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
          1,
          lockKey,
          lockValue,
        );
      } catch {
        // Lock expires on its own (290s TTL).
      }
    }
  }
}
