import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { AuthService } from './auth.service.js';

/**
 * Placeholder controller for M1 — register/login/refresh/logout (TDD §7.2).
 * TODO(M1): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('auth')
@Controller('auth')
export class AuthController {
  constructor(private readonly service: AuthService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] auth module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
