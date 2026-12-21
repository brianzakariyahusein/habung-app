import { BullModule } from '@nestjs/bullmq';
import { Global, Module } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import type { AppConfig } from '../config/configuration.js';

/** Queue names used across the backend (TDD §2.2, §13). */
export const QUEUE_NAMES = {
  ingestion: 'ingestion',
  categorization: 'categorization',
  insights: 'insights',
  reminders: 'reminders',
  imports: 'imports',
  emailSync: 'email-sync',
} as const;

/**
 * BullMQ + Redis connection.
 * Workers/processors are intentionally not implemented yet — add them per
 * module when the corresponding feature is built (TDD §6.3, §6.6, §6.10, §6.11).
 */
@Global()
@Module({
  imports: [
    BullModule.forRootAsync({
      inject: [ConfigService],
      useFactory: (config: ConfigService<AppConfig, true>) => {
        const redis = config.get('redis', { infer: true });
        return {
          connection: {
            host: redis.host,
            port: redis.port,
            password: redis.password,
          },
        };
      },
    }),
    BullModule.registerQueue(
      ...Object.values(QUEUE_NAMES).map((name) => ({ name })),
    ),
  ],
  exports: [BullModule],
})
export class QueueModule {}
