import { Body, Controller, Delete, Get, Param, Patch, Post, Query, UseGuards } from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { AccountsService } from '../accounts/accounts.service';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { CreateContributionDto, CreateSavingsGoalDto, UpdateSavingsGoalDto } from './dto/savings.dto';
import { SavingsService } from './savings.service';

@Controller('savings-goals')
@UseGuards(JwtAuthGuard)
export class SavingsController {
  constructor(
    private readonly savingsService: SavingsService,
    private readonly accountsService: AccountsService,
  ) {}

  @Get()
  list(@CurrentUser() user: AuthenticatedUser, @Query('includeArchived') includeArchived?: string) {
    return this.savingsService.list(user.id, includeArchived === 'true' || includeArchived === '1');
  }

  @Post()
  create(@CurrentUser() user: AuthenticatedUser, @Body() dto: CreateSavingsGoalDto) {
    return this.savingsService.create(user.id, dto);
  }

  @Get(':id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.savingsService.get(user.id, id);
  }

  @Patch(':id')
  update(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: UpdateSavingsGoalDto,
  ) {
    return this.savingsService.update(user.id, id, dto);
  }

  @Delete(':id')
  archive(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.savingsService.archive(user.id, id);
  }

  /** Combined payload for the savings detail screen so goal + accounts load in one request. */
  @Get(':id/overview')
  async overview(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    const [goal, accounts] = await Promise.all([
      this.savingsService.get(user.id, id),
      this.accountsService.list(user.id),
    ]);
    return { goal, accounts };
  }

  @Get(':id/contributions')
  listContributions(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.savingsService.listContributions(user.id, id);
  }

  @Post(':id/contributions')
  addContribution(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: CreateContributionDto,
  ) {
    return this.savingsService.addContribution(user.id, id, dto);
  }

  @Post(':id/contributions/:cid/void')
  voidContribution(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Param('cid') contributionId: string,
  ) {
    return this.savingsService.voidContribution(user.id, id, contributionId);
  }
}
