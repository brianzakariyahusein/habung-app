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
import { BudgetPeriod } from '@prisma/client';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { BudgetsService } from './budgets.service';
import { CreateBudgetDto, UpdateBudgetDto } from './dto/budgets.dto';

@Controller()
@UseGuards(JwtAuthGuard)
export class BudgetsController {
  constructor(private readonly budgetsService: BudgetsService) {}

  @Get('budgets')
  list(@CurrentUser() user: AuthenticatedUser, @Query('includeArchived') includeArchived?: string) {
    return this.budgetsService.list(user.id, includeArchived === 'true' || includeArchived === '1');
  }

  @Get('budgets/status')
  status(@CurrentUser() user: AuthenticatedUser, @Query('period') period?: BudgetPeriod) {
    const selected =
      period && Object.values(BudgetPeriod).includes(period) ? period : BudgetPeriod.MONTHLY;
    return this.budgetsService.getStatus(user.id, selected);
  }

  @Get('budgets/:id/overview')
  overview(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.budgetsService.overview(user.id, id);
  }

  @Post('budgets')
  create(@CurrentUser() user: AuthenticatedUser, @Body() dto: CreateBudgetDto) {
    return this.budgetsService.create(user.id, dto);
  }

  @Patch('budgets/:id')
  update(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdateBudgetDto,
  ) {
    return this.budgetsService.update(user.id, id, dto);
  }

  @Delete('budgets/:id')
  archive(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.budgetsService.archive(user.id, id);
  }

  @Post('budget-recommendations')
  recommendations(@CurrentUser() user: AuthenticatedUser) {
    return this.budgetsService.recommendations(user.id);
  }
}
