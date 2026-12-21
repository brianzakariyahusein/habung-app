import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { DashboardService } from './dashboard.service.js';

/**
 * Placeholder controller for M10 — Beranda aggregate, summary, categories, cash flow (TDD §6.9).
 * TODO(M10): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('dashboard')
@Controller('dashboard')
export class DashboardController {
  constructor(private readonly service: DashboardService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] dashboard module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
