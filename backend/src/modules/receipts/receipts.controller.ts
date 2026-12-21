import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { ReceiptsService } from './receipts.service.js';

/**
 * Placeholder controller for M5 — receipt OCR extraction & attachments (TDD §6.3.3).
 * TODO(M5): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('receipts')
@Controller('receipts')
export class ReceiptsController {
  constructor(private readonly service: ReceiptsService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] receipts module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
