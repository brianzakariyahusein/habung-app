import { INestApplicationContext, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { NestFactory } from '@nestjs/core';
import { AppModule } from './app.module';
import { IntegrationsService } from './modules/integrations/integrations.service';

/**
 * Worker entrypoint. Runs background jobs such as scheduled Gmail sync so new
 * bank/e-wallet emails are ingested even when the phone is offline or the app
 * is not open. BullMQ processors for exports/reminders/market data attach here.
 */
async function bootstrap() {
  const app = await NestFactory.createApplicationContext(AppModule);
  Logger.log('Habung worker started (Gmail auto-sync enabled)', 'Worker');
  const gmailTimer = startGmailAutoSync(app);

  const shutdown = async () => {
    clearInterval(gmailTimer);
    await app.close();
    process.exit(0);
  };
  process.once('SIGINT', shutdown);
  process.once('SIGTERM', shutdown);
}

function startGmailAutoSync(app: INestApplicationContext): NodeJS.Timeout {
  const integrations = app.get(IntegrationsService);
  const config = app.get(ConfigService);
  const configured = config.get<number>('gmail.syncIntervalSeconds') ?? 60;
  const intervalSeconds = Number.isFinite(configured) ? Math.max(15, configured) : 60;
  let running = false;

  const run = async () => {
    if (running) return;
    running = true;
    try {
      const results = await integrations.syncAllConnectedGmail();
      if (results.length > 0) {
        const failed = results.filter((item) => !item.ok).length;
        const ingested = results.reduce((total, item) => total + (item.ingested ?? 0), 0);
        Logger.log(
          `Gmail auto-sync: ${results.length} integration(s), ${ingested} new email(s), ${failed} failed`,
          'Worker',
        );
      }
    } catch (error) {
      Logger.warn(
        `Gmail auto-sync tick failed: ${error instanceof Error ? error.message : 'unknown'}`,
        'Worker',
      );
    } finally {
      running = false;
    }
  };

  void run();
  return setInterval(() => void run(), intervalSeconds * 1000);
}

void bootstrap();
