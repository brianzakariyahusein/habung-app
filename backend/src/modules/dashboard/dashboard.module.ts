import { Module } from '@nestjs/common';
import { BudgetsModule } from '../budgets/budgets.module';
import { InvestmentsModule } from '../investments/investments.module';
import { NotificationsModule } from '../notifications/notifications.module';
import { SavingsModule } from '../savings/savings.module';
import { DashboardController } from './dashboard.controller';
import { DashboardService } from './dashboard.service';

@Module({
  imports: [BudgetsModule, SavingsModule, InvestmentsModule, NotificationsModule],
  controllers: [DashboardController],
  providers: [DashboardService],
  exports: [DashboardService],
})
export class DashboardModule {}
