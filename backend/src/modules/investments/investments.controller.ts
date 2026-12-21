import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { InvestmentsService } from './investments.service.js';

/**
 * Placeholder controller for M14 — holdings, valuations, funding/withdrawal transfers (TDD §6.15).
 * TODO(M14): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('investments')
@Controller('investments')
export class InvestmentsController {
  constructor(private readonly service: InvestmentsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] investments module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
