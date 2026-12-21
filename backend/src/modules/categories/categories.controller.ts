import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { CategoriesService } from './categories.service.js';

/**
 * Placeholder controller for M7 — system/custom categories, categorization feedback & learned rules (TDD §6.6).
 * TODO(M7): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('categories')
@Controller('categories')
export class CategoriesController {
  constructor(private readonly service: CategoriesService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] categories module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
