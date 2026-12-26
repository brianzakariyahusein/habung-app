import { Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { NestFactory } from '@nestjs/core';
import { AppModule } from './app.module';
import { IntegrationsService } from './modules/integrations/integrations.service';

/**
 * Worker entrypoint. Besides wiring the application context, it runs a periodic
 * Gmail catch-up sync for connected integrations so emails are ingested even
 * when the phone did not trigger the immediate sync (for example when Gmail
 * notifications are disabled, the device is offline, or the app process was
 * killed). The device still triggers an immediate sync on Gmail notifications.
 */
async function bootstrap() {
  const app = await NestFactory.createApplicationContext(AppModule);
  const config = app.get(ConfigService);
  const integrations = app.get(IntegrationsService);
  const intervalSeconds = Math.max(15, config.get<number>('gmail.syncIntervalSeconds') ?? 60);

  let running = false;
  const runCatchUpSync = async () => {
    if (running) return;
    running = true;
    try {
      const result = await integrations.syncAllConnectedGmail();
      if (result.synced > 0 || result.failed > 0) {
        Logger.log(
          `Gmail catch-up sync: ${result.synced} ok, ${result.failed} failed`,
          'Worker',
        );
      }
    } catch (error) {
      Logger.warn(
        `Gmail catch-up sync failed: ${error instanceof Error ? error.message : 'unknown'}`,
        'Worker',
      );
    } finally {
      running = false;
    }
  };

  const timer = setInterval(() => {
    void runCatchUpSync();
  }, intervalSeconds * 1000);
  Logger.log(
    `Habung worker started; Gmail catch-up sync every ${intervalSeconds}s`,
    'Worker',
  );
  void runCatchUpSync();

  const shutdown = async () => {
    clearInterval(timer);
    await app.close();
    process.exit(0);
  };
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
}

void bootstrap();
