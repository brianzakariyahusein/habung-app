import { Logger } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import { AppModule } from './app.module';

/**
 * Worker entrypoint. The queue processor is intentionally lightweight for the
 * local setup phase; it verifies wiring and exposes a clean place to attach
 * BullMQ processors for ingestion, exports, reminders, market data, and sync.
 */
async function bootstrap() {
  const app = await NestFactory.createApplicationContext(AppModule);
  Logger.log('Habung worker started (queue processors pending runtime dependencies)', 'Worker');
  const shutdown = async () => {
    await app.close();
    process.exit(0);
  };
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
}

void bootstrap();
