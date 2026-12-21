import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { RemindersService } from './reminders.service.js';

/**
 * Placeholder controller for M11 — reminder/notification preferences & delivery dedupe (TDD §6.11).
 * TODO(M11): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('reminders')
@Controller('reminders')
export class RemindersController {
  constructor(private readonly service: RemindersService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] reminders module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
