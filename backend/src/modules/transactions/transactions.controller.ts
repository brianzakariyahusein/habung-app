import {
  Body,
  Controller,
  Delete,
  Get,
  Headers,
  Param,
  Patch,
  Post,
  Query,
  Req,
  UseGuards,
} from '@nestjs/common';
import { Request } from 'express';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { IdempotencyService } from '../../common/idempotency.service';
import { AccountsService } from '../accounts/accounts.service';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { CategoriesService } from '../categories/categories.service';
import {
  ConfirmTransactionDto,
  ConfirmTransferDto,
  CreateTransactionDto,
  UpdateTransactionCategoryDto,
  UpdateTransactionDto,
} from './dto/transactions.dto';
import { TransactionsService } from './transactions.service';

@Controller('transactions')
@UseGuards(JwtAuthGuard)
export class TransactionsController {
  constructor(
    private readonly transactionsService: TransactionsService,
    private readonly idempotency: IdempotencyService,
    private readonly accountsService: AccountsService,
    private readonly categoriesService: CategoriesService,
  ) {}

  @Get()
  list(
    @CurrentUser() user: AuthenticatedUser,
    @Query('cursor') cursor?: string,
    @Query('limit') limit?: string,
    @Query('accountId') accountId?: string,
    @Query('categoryId') categoryId?: string,
    @Query('type') type?: string,
    @Query('status') status?: string,
    @Query('source') source?: string,
    @Query('from') from?: string,
    @Query('to') to?: string,
    @Query('uncategorized') uncategorized?: string,
  ) {
    return this.transactionsService.list(user.id, {
      cursor,
      limit: limit ? Number.parseInt(limit, 10) : undefined,
      accountId,
      categoryId,
      type,
      status,
      source,
      from,
      to,
      uncategorized,
    });
  }

  /** Combined payload for the "Perlu Ditinjau" screen: one request instead of three. */
  @Get('review')
  async review(@CurrentUser() user: AuthenticatedUser) {
    const [transactions, accounts, categories] = await Promise.all([
      this.transactionsService.list(user.id, { status: 'PENDING_REVIEW', limit: 100 }),
      this.accountsService.list(user.id),
      this.categoriesService.list(user.id),
    ]);
    return { transactions, accounts, categories };
  }

  @Post()
  create(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: CreateTransactionDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.transactionsService.create(user.id, dto),
    );
  }

  @Get(':id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.transactionsService.get(user.id, id);
  }

  @Patch(':id')
  update(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdateTransactionDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.transactionsService.update(user.id, id, dto),
    );
  }

  @Delete(':id')
  void(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.transactionsService.void(user.id, id);
  }

  @Patch(':id/category')
  updateCategory(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdateTransactionCategoryDto,
  ) {
    return this.transactionsService.updateCategory(user.id, id, dto);
  }

  @Post(':id/confirm')
  confirm(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: ConfirmTransactionDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.transactionsService.confirm(user.id, id, dto),
    );
  }

  @Post(':id/confirm-transfer')
  confirmTransfer(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: ConfirmTransferDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.transactionsService.confirmTransfer(user.id, id, dto),
    );
  }

  @Post(':id/dismiss')
  dismiss(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.transactionsService.dismiss(user.id, id);
  }

  @Get(':id/sources')
  sources(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.transactionsService.listSources(user.id, id);
  }

  @Post(':id/sources/:eventId/unmerge')
  unmerge(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Param('eventId') eventId: string,
  ) {
    return this.transactionsService.unmergeSource(user.id, id, eventId);
  }
}
