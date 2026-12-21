import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { ImportsService } from './imports.service.js';

/**
 * Placeholder controller for M6 — historical CSV import, analysis-only, never touches ledger (TDD §6.3.4).
 * TODO(M6): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('imports')
@Controller('imports')
export class ImportsController {
  constructor(private readonly service: ImportsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] imports module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
