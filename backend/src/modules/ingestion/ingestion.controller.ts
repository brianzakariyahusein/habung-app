import { Body, Controller, HttpCode, HttpStatus, Post, UseGuards } from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { EmailIngestionDto, NotificationIngestionDto } from './dto/ingestion.dto';
import { IngestionService } from './ingestion.service';
import { LogsService } from '../logs/logs.service';

@Controller('ingestions')
@UseGuards(JwtAuthGuard)
export class IngestionController {
  constructor(
    private readonly ingestionService: IngestionService,
    private readonly logs: LogsService,
  ) {}

  @Post('notification')
  @HttpCode(HttpStatus.OK)
  async ingestNotification(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: NotificationIngestionDto,
  ) {
    const result = await this.ingestionService.ingestNotification(user.id, dto);
    await this.logIngestion(user.id, 'NOTIFICATION', dto.packageName, result);
    return result;
  }

  @Post('email')
  @HttpCode(HttpStatus.OK)
  async ingestEmail(@CurrentUser() user: AuthenticatedUser, @Body() dto: EmailIngestionDto) {
    const result = await this.ingestionService.ingestEmail(user.id, dto);
    await this.logIngestion(user.id, 'EMAIL', dto.sender, result);
    return result;
  }

  private async logIngestion(
    userId: string,
    source: string,
    sourceName: string,
    result: { status?: string; reason?: string; message?: string; merged?: boolean; duplicate?: boolean },
  ): Promise<void> {
    const status = result.status ?? 'UNKNOWN';
    const level = status === 'POSTED' || result.merged || result.duplicate ? 'SUCCESS' : 'WARNING';
    await this.logs.record({
      level,
      category: 'INGESTION',
      action: `${source}_INGEST`,
      message:
        status === 'POSTED'
          ? `${source} dari ${sourceName}: transaksi berhasil dicatat`
          : `${source} dari ${sourceName}: ${status}${result.reason ? ` (${result.reason})` : ''}`,
      userId,
      meta: { source, sourceName, status, reason: result.reason ?? null },
    });
  }
}
