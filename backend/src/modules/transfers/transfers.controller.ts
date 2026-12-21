import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { TransfersService } from './transfers.service.js';

/**
 * Placeholder controller for M3 — internal transfers & cash withdrawals as paired ledger rows (TDD §6.1–6.2).
 * TODO(M3): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('transfers')
@Controller('transfers')
export class TransfersController {
  constructor(private readonly service: TransfersService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] transfers module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
