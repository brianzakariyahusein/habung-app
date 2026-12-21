import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { SubscriptionsService } from './subscriptions.service.js';

/**
 * Placeholder controller for M13 — subscriptions CRUD, suggestions & 7d/1d due reminders (TDD §6.14).
 * TODO(M13): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('subscriptions')
@Controller('subscriptions')
export class SubscriptionsController {
  constructor(private readonly service: SubscriptionsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] subscriptions module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
