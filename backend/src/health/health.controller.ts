import { Controller, Get } from '@nestjs/common';
import { PrismaService } from '../prisma/prisma.service';
import { RedisService } from '../redis/redis.service';
import { StorageService } from '../storage/storage.service';

@Controller('health')
export class HealthController {
  constructor(
    private readonly prisma: PrismaService,
    private readonly redis: RedisService,
    private readonly storage: StorageService,
  ) {}

  @Get()
  async getHealth() {
    const checks = {
      database: false,
      redis: false,
      storage: false,
    };
    try {
      await this.prisma.$queryRaw`SELECT 1`;
      checks.database = true;
    } catch {
      checks.database = false;
    }
    checks.redis = await this.redis.ping();
    checks.storage = await this.storage.checkHealth();
    const ok = checks.database && checks.redis && checks.storage;
    return {
      status: ok ? 'ok' : 'degraded',
      service: 'habung-backend',
      timestamp: new Date().toISOString(),
      checks,
    };
  }
}
