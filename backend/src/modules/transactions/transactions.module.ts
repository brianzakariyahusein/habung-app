import { Module } from '@nestjs/common';
import { AccountsModule } from '../accounts/accounts.module';
import { CategoriesModule } from '../categories/categories.module';
import { TransfersController } from './transfers.controller';
import { TransfersService } from './transfers.service';
import { TransactionsController } from './transactions.controller';
import { TransactionsService } from './transactions.service';

@Module({
  imports: [CategoriesModule, AccountsModule],
  controllers: [TransactionsController, TransfersController],
  providers: [TransactionsService, TransfersService],
  exports: [TransactionsService, TransfersService],
})
export class TransactionsModule {}
