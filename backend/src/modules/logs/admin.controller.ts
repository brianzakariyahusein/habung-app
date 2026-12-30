import { Controller, Get, HttpCode, HttpStatus, Post, Query, UseGuards } from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { AdminGuard } from './admin.guard';
import { LogsService } from './logs.service';

@Controller('admin')
@UseGuards(JwtAuthGuard, AdminGuard)
export class AdminController {
  constructor(private readonly logs: LogsService) {}

  @Get('logs')
  list(
    @Query('level') level?: string,
    @Query('category') category?: string,
    @Query('limit') limit?: string,
    @Query('q') q?: string,
  ) {
    return this.logs.list({
      level,
      category,
      q,
      limit: limit ? Number.parseInt(limit, 10) || 100 : 100,
    });
  }

  /** Lets the admin screen verify connectivity and write a marker entry to the log stream. */
  @Post('logs/ping')
  @HttpCode(HttpStatus.OK)
  async ping(@CurrentUser() user: AuthenticatedUser) {
    await this.logs.record({
      level: 'SUCCESS',
      category: 'ADMIN',
      action: 'API_TEST',
      message: 'Tes koneksi dari aplikasi Android berhasil',
      userId: user.id,
      statusCode: 200,
      meta: { source: 'android-admin-logs' },
    });
    return { ok: true, checkedAt: new Date().toISOString() };
  }
}
