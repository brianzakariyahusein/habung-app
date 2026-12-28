import { Body, Controller, HttpCode, HttpStatus, Post, UseGuards } from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { EmailIngestionDto, NotificationIngestionDto } from './dto/ingestion.dto';
import { IngestionService } from './ingestion.service';

@Controller('ingestions')
@UseGuards(JwtAuthGuard)
export class IngestionController {
  constructor(private readonly ingestionService: IngestionService) {}

  @Post('notification')
  @HttpCode(HttpStatus.OK)
  ingestNotification(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: NotificationIngestionDto,
  ) {
    return this.ingestionService.ingestNotification(user.id, dto);
  }

  @Post('email')
  @HttpCode(HttpStatus.OK)
  ingestEmail(@CurrentUser() user: AuthenticatedUser, @Body() dto: EmailIngestionDto) {
    return this.ingestionService.ingestEmail(user.id, dto);
  }
}
