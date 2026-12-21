import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { SavingsService } from './savings.service.js';

/**
 * Placeholder controller for M9 — savings goals & contributions, tracking only (TDD §6.8).
 * TODO(M9): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('savings')
@Controller('savings-goals')
export class SavingsController {
  constructor(private readonly service: SavingsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] savings module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
