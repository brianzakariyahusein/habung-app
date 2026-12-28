import { Module } from '@nestjs/common';
import { CategoriesModule } from '../categories/categories.module';
import { PaymentRoutinesController } from './payment-routines.controller';
import { PaymentRoutinesService } from './payment-routines.service';

@Module({
  imports: [CategoriesModule],
  controllers: [PaymentRoutinesController],
  providers: [PaymentRoutinesService],
  exports: [PaymentRoutinesService],
})
export class PaymentRoutinesModule {}
