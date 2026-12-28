import { Controller, Get, Query, UseGuards } from '@nestjs/common';
import { BudgetPeriod } from '@prisma/client';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { DashboardService } from './dashboard.service';

@Controller('dashboard')
@UseGuards(JwtAuthGuard)
export class DashboardController {
  constructor(private readonly dashboardService: DashboardService) {}

  @Get('home')
  home(@CurrentUser() user: AuthenticatedUser) {
    return this.dashboardService.home(user.id);
  }

  @Get('summary')
  summary(
    @CurrentUser() user: AuthenticatedUser,
    @Query('from') from?: string,
    @Query('to') to?: string,
  ) {
    return this.dashboardService.summary(user.id, { from, to });
  }

  @Get('categories')
  categories(
    @CurrentUser() user: AuthenticatedUser,
    @Query('from') from?: string,
    @Query('to') to?: string,
  ) {
    return this.dashboardService.categories(user.id, { from, to });
  }

  @Get('cashflow')
  cashflow(
    @CurrentUser() user: AuthenticatedUser,
    @Query('from') from?: string,
    @Query('to') to?: string,
    @Query('bucket') bucket?: string,
  ) {
    return this.dashboardService.cashflow(user.id, { from, to, bucket });
  }

  @Get('budgets')
  budgets(@CurrentUser() user: AuthenticatedUser, @Query('period') period?: BudgetPeriod) {
    const selected =
      period && Object.values(BudgetPeriod).includes(period) ? period : BudgetPeriod.MONTHLY;
    return this.dashboardService.budgets(user.id, selected);
  }

  @Get('savings')
  savings(@CurrentUser() user: AuthenticatedUser) {
    return this.dashboardService.savingsSummary(user.id);
  }
}
