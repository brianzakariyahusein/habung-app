import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { AccountsService } from './accounts.service.js';

/**
 * Placeholder controller for M2 — multiple accounts, wallet-card metadata, initial balance (TDD §6.1).
 * TODO(M2): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('accounts')
@Controller('accounts')
export class AccountsController {
  constructor(private readonly service: AccountsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] accounts module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
