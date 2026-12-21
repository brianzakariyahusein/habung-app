import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { InsightsService } from './insights.service.js';

/**
 * Placeholder controller for M11 — AI insights & budget recommendations + investment-advice guardrail (TDD §6.10, §6.16).
 * TODO(M11): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('insights')
@Controller('insights')
export class InsightsController {
  constructor(private readonly service: InsightsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] insights module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
