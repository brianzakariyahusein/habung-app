import { NestFactory } from '@nestjs/core';
import { Logger, RequestMethod, ValidationPipe } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { AppModule } from './app.module';
import { BigIntSerializerInterceptor } from './common/bigint-serializer.interceptor';
import { HttpExceptionFilter } from './common/http-exception.filter';
import { LogsService } from './modules/logs/logs.service';
import { validateRuntimeEnv } from './config/validate-env';

async function bootstrap() {
  validateRuntimeEnv();
  const app = await NestFactory.create(AppModule, { bufferLogs: false });
  const config = app.get(ConfigService);
  // Keep `/` unprefixed so visiting the deployment URL shows service info
  // instead of a confusing 404; every API route still lives under `/v1`.
  app.setGlobalPrefix('v1', {
    exclude: [{ path: '/', method: RequestMethod.GET }],
  });
  app.enableCors({ origin: true, credentials: true });
  app.useGlobalPipes(
    new ValidationPipe({
      whitelist: true,
      forbidNonWhitelisted: true,
      transform: true,
      transformOptions: { enableImplicitConversion: false },
    }),
  );
  app.useGlobalFilters(new HttpExceptionFilter(app.get(LogsService)));
  app.useGlobalInterceptors(new BigIntSerializerInterceptor());
  const port = config.get<number>('app.port') ?? 3000;
  // Vercel's NestJS zero-config runtime instruments app.listen() (no host arg needed).
  await app.listen(port);
  Logger.log(`Habung API listening on port ${port} (prefix /v1)`, 'Bootstrap');
}

void bootstrap();
