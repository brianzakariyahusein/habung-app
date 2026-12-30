import { Global, Module } from '@nestjs/common';
import { APP_INTERCEPTOR } from '@nestjs/core';
import { AdminController } from './admin.controller';
import { AdminGuard } from './admin.guard';
import { ApiLoggingInterceptor } from './api-logging.interceptor';
import { LogsService } from './logs.service';

@Global()
@Module({
  controllers: [AdminController],
  providers: [
    LogsService,
    AdminGuard,
    { provide: APP_INTERCEPTOR, useClass: ApiLoggingInterceptor },
  ],
  exports: [LogsService],
})
export class LogsModule {}
