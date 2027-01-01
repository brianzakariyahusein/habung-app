import {
  Body,
  Controller,
  Delete,
  Get,
  Param,
  Patch,
  Post,
  Query,
  UseGuards,
} from '@nestjs/common';
import { AccountStatus } from '@prisma/client';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { IdempotencyService } from '../../common/idempotency.service';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { AccountsService } from './accounts.service';
import { CreateAccountDto, UpdateAccountBalanceDto, UpdateAccountDto } from './dto/accounts.dto';

@Controller('accounts')
@UseGuards(JwtAuthGuard)
export class AccountsController {
  constructor(
    private readonly accountsService: AccountsService,
    private readonly idempotency: IdempotencyService,
  ) {}

  @Get()
  list(
    @CurrentUser() user: AuthenticatedUser,
    @Query('status') status?: AccountStatus,
    @Query('includeArchived') includeArchived?: string,
  ) {
    return this.accountsService.list(
      user.id,
      status && Object.values(AccountStatus).includes(status) ? status : undefined,
      includeArchived === 'true' || includeArchived === '1',
    );
  }

  @Post()
  create(@CurrentUser() user: AuthenticatedUser, @Body() dto: CreateAccountDto) {
    return this.accountsService.create(user.id, dto);
  }

  @Get(':id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.accountsService.get(user.id, id);
  }

  /** Account detail + recent account transaction history for the detail page. */
  @Get(':id/overview')
  overview(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Query('limit') limit?: string,
    @Query('cursor') cursor?: string,
  ) {
    return this.accountsService.overview(
      user.id,
      id,
      limit ? Number.parseInt(limit, 10) : undefined,
      cursor,
    );
  }

  @Patch(':id')
  update(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdateAccountDto,
  ) {
    return this.accountsService.update(user.id, id, dto);
  }

  @Patch(':id/balance')
  updateBalance(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdateAccountBalanceDto,
  ) {
    return this.accountsService.updateBalance(user.id, id, dto);
  }

  @Get(':id/audits')
  audits(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.accountsService.audits(user.id, id);
  }

  @Delete(':id')
  archive(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.accountsService.archive(user.id, id);
  }
}
