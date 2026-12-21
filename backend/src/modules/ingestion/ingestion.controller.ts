import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { IngestionService } from './ingestion.service.js';

/**
 * Placeholder controller for M4 — notification & email ingestion pipeline, parsing, dedupe (TDD §6.3–6.5).
 * TODO(M4): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('ingestion')
@Controller('ingestions')
export class IngestionController {
  constructor(private readonly service: IngestionService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] ingestion module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
