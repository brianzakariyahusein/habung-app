import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { TransactionsService } from './transactions.service.js';

/**
 * Placeholder controller for M3 — income/expense, pending review, audit, balance ledger (TDD §6.1, §7.2).
 * TODO(M3): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('transactions')
@Controller('transactions')
export class TransactionsController {
  constructor(private readonly service: TransactionsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] transactions module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
