import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { UsersService } from './users.service.js';

/**
 * Placeholder controller for M1 — profile, onboarding personalization, preferences (TDD §7.2).
 * TODO(M1): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('users')
@Controller('users')
export class UsersController {
  constructor(private readonly service: UsersService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] users module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
