import { Module } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import configuration from './config/configuration';
import { CommonModule } from './common/common.module';
import { PrismaModule } from './prisma/prisma.module';
import { RedisModule } from './redis/redis.module';
import { StorageModule } from './storage/storage.module';
import { LedgerModule } from './modules/ledger/ledger.module';
import { HealthModule } from './health/health.module';
import { AuthModule } from './modules/auth/auth.module';
import { UsersModule } from './modules/users/users.module';
import { CatalogModule } from './modules/catalog/catalog.module';
import { CategoriesModule } from './modules/categories/categories.module';
import { AccountsModule } from './modules/accounts/accounts.module';
import { TransactionsModule } from './modules/transactions/transactions.module';
import { IngestionModule } from './modules/ingestion/ingestion.module';
import { BudgetsModule } from './modules/budgets/budgets.module';
import { SavingsModule } from './modules/savings/savings.module';
import { PaymentRoutinesModule } from './modules/payment-routines/payment-routines.module';
import { InvestmentsModule } from './modules/investments/investments.module';
import { ChatModule } from './modules/chat/chat.module';
import { DashboardModule } from './modules/dashboard/dashboard.module';
import { InsightsModule } from './modules/insights/insights.module';
import { NotificationsModule } from './modules/notifications/notifications.module';
import { ExportsModule } from './modules/exports/exports.module';
import { AttachmentsModule } from './modules/attachments/attachments.module';
import { ImportsModule } from './modules/imports/imports.module';
import { IntegrationsModule } from './modules/integrations/integrations.module';
import { InternalModule } from './modules/internal/internal.module';
import { LogsModule } from './modules/logs/logs.module';
import { SyncModule } from './modules/sync/sync.module';

@Module({
  imports: [
    ConfigModule.forRoot({ isGlobal: true, load: [configuration] }),
    LogsModule,
    CommonModule,
    PrismaModule,
    RedisModule,
    StorageModule,
    LedgerModule,
    HealthModule,
    AuthModule,
    UsersModule,
    CatalogModule,
    CategoriesModule,
    AccountsModule,
    TransactionsModule,
    IngestionModule,
    BudgetsModule,
    SavingsModule,
    PaymentRoutinesModule,
    InvestmentsModule,
    ChatModule,
    DashboardModule,
    InsightsModule,
    NotificationsModule,
    ExportsModule,
    AttachmentsModule,
    ImportsModule,
    IntegrationsModule,
    InternalModule,
    SyncModule,
  ],
})
export class AppModule {}
