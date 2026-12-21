import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { IntegrationsService } from './integrations.service.js';

/**
 * Placeholder controller for M4 — Gmail OAuth connect/callback/sync/disconnect (TDD §6.3.2).
 * TODO(M4): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('integrations')
@Controller('integrations')
export class IntegrationsController {
  constructor(private readonly service: IntegrationsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] integrations module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
