import { Module } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import configuration from './config/configuration.js';
import { HealthModule } from './health/health.module.js';
import { PrismaModule } from './prisma/prisma.module.js';
import { QueueModule } from './queue/queue.module.js';
import { StorageModule } from './storage/storage.module.js';
import { AccountsModule } from './modules/accounts/accounts.module.js';
import { AuthModule } from './modules/auth/auth.module.js';
import { BudgetsModule } from './modules/budgets/budgets.module.js';
import { CategoriesModule } from './modules/categories/categories.module.js';
import { ChatModule } from './modules/chat/chat.module.js';
import { DashboardModule } from './modules/dashboard/dashboard.module.js';
import { ImportsModule } from './modules/imports/imports.module.js';
import { IngestionModule } from './modules/ingestion/ingestion.module.js';
import { InsightsModule } from './modules/insights/insights.module.js';
import { IntegrationsModule } from './modules/integrations/integrations.module.js';
import { InvestmentsModule } from './modules/investments/investments.module.js';
import { ReceiptsModule } from './modules/receipts/receipts.module.js';
import { RemindersModule } from './modules/reminders/reminders.module.js';
import { SavingsModule } from './modules/savings/savings.module.js';
import { SubscriptionsModule } from './modules/subscriptions/subscriptions.module.js';
import { SyncModule } from './modules/sync/sync.module.js';
import { TransactionsModule } from './modules/transactions/transactions.module.js';
import { TransfersModule } from './modules/transfers/transfers.module.js';
import { UsersModule } from './modules/users/users.module.js';

/**
 * Habung backend application module.
 *
 * Module map follows docs/3. TECHNICAL_DESIGN_DOCUMENT.md §4 (M1–M17).
 * Feature modules currently contain placeholder controllers/services only.
 */
@Module({
  imports: [
    ConfigModule.forRoot({
      isGlobal: true,
      envFilePath: ['.env'],
      load: [configuration],
    }),
    PrismaModule,
    QueueModule,
    StorageModule,
    HealthModule,
    // M1 Auth, Profile, Onboarding
    AuthModule,
    UsersModule,
    // M2 Accounts
    AccountsModule,
    // M3 Transactions, Transfers, Cash Withdrawal
    TransactionsModule,
    TransfersModule,
    // M4 Notification & Email Ingestion
    IngestionModule,
    IntegrationsModule,
    // M5 Receipt OCR & Attachments
    ReceiptsModule,
    // M6 Historical Import
    ImportsModule,
    // M7 Categorization & Learning
    CategoriesModule,
    // M8 Budgets
    BudgetsModule,
    // M9 Savings Goals
    SavingsModule,
    // M10 Dashboard
    DashboardModule,
    // M11 AI Insights, Reminders, Notifications
    InsightsModule,
    RemindersModule,
    // M12 Platform, Security, Sync
    SyncModule,
    // M13 Subscriptions
    SubscriptionsModule,
    // M14 Investments
    InvestmentsModule,
    // M15 AI Chat & Voice
    ChatModule,
  ],
})
export class AppModule {}
