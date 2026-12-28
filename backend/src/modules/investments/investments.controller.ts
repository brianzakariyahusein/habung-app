import {
  Body,
  Controller,
  Delete,
  Get,
  Headers,
  Param,
  Post,
  Query,
  Req,
  UseGuards,
} from '@nestjs/common';
import { Request } from 'express';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { IdempotencyService } from '../../common/idempotency.service';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import {
  CreateInvestmentTransactionDto,
  InstrumentHistoryQueryDto,
  ListInstrumentsDto,
  ListInvestmentTransactionsDto,
  QuotesQueryDto,
} from './dto/investments.dto';
import { InvestmentsService } from './investments.service';

@Controller()
@UseGuards(JwtAuthGuard)
export class InvestmentsController {
  constructor(
    private readonly investmentsService: InvestmentsService,
    private readonly idempotency: IdempotencyService,
  ) {}

  @Get('instruments')
  listInstruments(@CurrentUser() user: AuthenticatedUser, @Query() query: ListInstrumentsDto) {
    return this.investmentsService.listInstruments(user.id, query);
  }

  @Get('instruments/:id')
  getInstrument(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.investmentsService.getInstrument(user.id, id);
  }

  @Get('instruments/:id/history')
  getInstrumentHistory(
    @CurrentUser() _user: AuthenticatedUser,
    @Param('id') id: string,
    @Query() query: InstrumentHistoryQueryDto,
  ) {
    return this.investmentsService.getInstrumentHistory(id, query.period);
  }

  @Get('market/quotes')
  getQuotes(@Query() query: QuotesQueryDto) {
    return this.investmentsService.getQuotes(query);
  }

  @Get('investments/portfolio')
  getPortfolio(@CurrentUser() user: AuthenticatedUser) {
    return this.investmentsService.getPortfolio(user.id);
  }

  @Get('investments/transactions')
  listTransactions(
    @CurrentUser() user: AuthenticatedUser,
    @Query() query: ListInvestmentTransactionsDto,
  ) {
    return this.investmentsService.listTransactions(user.id, query);
  }

  @Post('investments/transactions')
  createTransaction(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: CreateInvestmentTransactionDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.investmentsService.createTransaction(user.id, dto),
    );
  }

  @Delete('investments/transactions/:id')
  voidTransaction(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.investmentsService.voidTransaction(user.id, id);
  }
}
