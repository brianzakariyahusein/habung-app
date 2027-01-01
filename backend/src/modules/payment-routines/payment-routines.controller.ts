import { Body, Controller, Delete, Get, Param, Patch, Post, Query, UseGuards } from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import {
  AcceptRoutineSuggestionDto,
  CreatePaymentRoutineDto,
  UpdatePaymentRoutineDto,
  UpdatePaymentRoutinePreferencesDto,
} from './dto/payment-routines.dto';
import { PaymentRoutinesService } from './payment-routines.service';

@Controller('payment-routines')
@UseGuards(JwtAuthGuard)
export class PaymentRoutinesController {
  constructor(private readonly routinesService: PaymentRoutinesService) {}

  @Get()
  list(@CurrentUser() user: AuthenticatedUser, @Query('includeArchived') includeArchived?: string) {
    return this.routinesService.list(
      user.id,
      includeArchived === 'true' || includeArchived === '1',
    );
  }

  @Get('summary')
  summary(@CurrentUser() user: AuthenticatedUser) {
    return this.routinesService.summary(user.id);
  }

  @Get('suggestions')
  suggestions(@CurrentUser() user: AuthenticatedUser) {
    return this.routinesService.suggestions(user.id);
  }

  @Post('suggestions/:id/accept')
  acceptSuggestion(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') transactionId: string,
    @Body() dto: AcceptRoutineSuggestionDto,
  ) {
    return this.routinesService.acceptSuggestion(user.id, transactionId, dto);
  }

  @Get('overview')
  overview(@CurrentUser() user: AuthenticatedUser) {
    return this.routinesService.overview(user.id);
  }

  @Get(':id/overview')
  detailOverview(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.routinesService.detailOverview(user.id, id);
  }

  @Get('preferences')
  getPreferences(@CurrentUser() user: AuthenticatedUser) {
    return this.routinesService.getPreferences(user.id);
  }

  @Patch('preferences')
  updatePreferences(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: UpdatePaymentRoutinePreferencesDto,
  ) {
    return this.routinesService.updatePreferences(user.id, dto);
  }

  @Post()
  create(@CurrentUser() user: AuthenticatedUser, @Body() dto: CreatePaymentRoutineDto) {
    return this.routinesService.create(user.id, dto);
  }

  @Get(':id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.routinesService.get(user.id, id);
  }

  @Patch(':id')
  update(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdatePaymentRoutineDto,
  ) {
    return this.routinesService.update(user.id, id, dto);
  }

  @Delete(':id')
  archive(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.routinesService.archive(user.id, id);
  }
}
