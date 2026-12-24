import {
  Body,
  Controller,
  Delete,
  Get,
  HttpCode,
  HttpStatus,
  Post,
  Query,
  UseGuards,
} from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { IntegrationsService } from './integrations.service';

@Controller('integrations')
export class IntegrationsController {
  constructor(private readonly integrationsService: IntegrationsService) {}

  @Post('gmail/connect')
  @UseGuards(JwtAuthGuard)
  connectGmail(@CurrentUser() user: AuthenticatedUser) {
    return this.integrationsService.startGmailConnect(user.id);
  }

  @Get('gmail/callback')
  gmailCallback(@Query('code') code?: string, @Query('state') state?: string) {
    return this.integrationsService.handleGmailCallback(code, state);
  }

  @Get()
  @UseGuards(JwtAuthGuard)
  list(@CurrentUser() user: AuthenticatedUser) {
    return this.integrationsService.list(user.id);
  }

  @Post('gmail/sync')
  @UseGuards(JwtAuthGuard)
  @HttpCode(HttpStatus.OK)
  syncGmail(@CurrentUser() user: AuthenticatedUser, @Body() _body: Record<string, unknown>) {
    return this.integrationsService.syncGmail(user.id);
  }

  @Delete('gmail')
  @UseGuards(JwtAuthGuard)
  disconnectGmail(@CurrentUser() user: AuthenticatedUser) {
    return this.integrationsService.disconnectGmail(user.id);
  }
}
