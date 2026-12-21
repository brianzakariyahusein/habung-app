import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { BudgetsService } from './budgets.service.js';

/**
 * Placeholder controller for M8 — budget plans, per-category budgets, status & alerts (TDD §6.7).
 * TODO(M8): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('budgets')
@Controller('budgets')
export class BudgetsController {
  constructor(private readonly service: BudgetsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] budgets module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
