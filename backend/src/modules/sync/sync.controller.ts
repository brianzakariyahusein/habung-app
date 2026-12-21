import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { SyncService } from './sync.service.js';

/**
 * Placeholder controller for M12 — offline pull/push sync & idempotency (TDD §8.2).
 * TODO(M12): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('sync')
@Controller('sync')
export class SyncController {
  constructor(private readonly service: SyncService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] sync module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
