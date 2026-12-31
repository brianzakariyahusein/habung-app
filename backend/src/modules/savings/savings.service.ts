import { Injectable } from '@nestjs/common';
import {
  Prisma,
  SavingsContributionStatus,
  SavingsGoalStatus,
} from '@prisma/client';
import { Errors } from '../../common/errors';
import {
  addDays,
  diffDays,
  formatDateOnly,
  localDateOnly,
  parseDateOnly,
} from '../../common/utils/dates';
import { PrismaService } from '../../prisma/prisma.service';
import {
  CreateContributionDto,
  CreateSavingsGoalDto,
  UpdateSavingsGoalDto,
} from './dto/savings.dto';

type GoalWithContributions = Prisma.SavingsGoalGetPayload<{
  include: { contributions: true };
}>;

@Injectable()
export class SavingsService {
  constructor(private readonly prisma: PrismaService) {}

  async list(userId: string, includeArchived = false) {
    const timeZone = await this.timeZoneFor(userId);
    const goals = await this.prisma.savingsGoal.findMany({
      where: { userId, ...(includeArchived ? {} : { status: { not: SavingsGoalStatus.ARCHIVED } }) },
      include: { contributions: { orderBy: { contributedAt: 'desc' } } },
      orderBy: { createdAt: 'asc' },
    });
    return Promise.all(goals.map((goal) => this.present(goal, timeZone)));
  }

  async get(userId: string, id: string) {
    const goal = await this.findOwned(userId, id);
    const presented = await this.present(goal);
    return {
      ...presented,
      contributions: goal.contributions.map((contribution) => this.presentContribution(contribution)),
    };
  }

  async create(userId: string, dto: CreateSavingsGoalDto) {
    const prefs = await this.prisma.userPreference.findUnique({ where: { userId } });
    const goal = await this.prisma.savingsGoal.create({
      data: {
        userId,
        name: dto.name.trim(),
        targetAmountMinor: BigInt(dto.targetAmountMinor),
        currency: (dto.currency ?? prefs?.currency ?? 'IDR').toUpperCase(),
        targetDate: dto.targetDate ? parseDateOnly(dto.targetDate) : null,
        icon: dto.icon,
        status: SavingsGoalStatus.ACTIVE,
      },
      include: { contributions: true },
    });
    return this.present(goal);
  }

  async update(userId: string, id: string, dto: UpdateSavingsGoalDto) {
    await this.findOwned(userId, id);
    const goal = await this.prisma.savingsGoal.update({
      where: { id },
      data: {
        ...(dto.name !== undefined ? { name: dto.name.trim() } : {}),
        ...(dto.targetAmountMinor !== undefined
          ? { targetAmountMinor: BigInt(dto.targetAmountMinor) }
          : {}),
        ...(dto.targetDate !== undefined ? { targetDate: parseDateOnly(dto.targetDate) } : {}),
        ...(dto.icon !== undefined ? { icon: dto.icon } : {}),
        ...(dto.status !== undefined ? { status: dto.status } : {}),
      },
      include: { contributions: { orderBy: { contributedAt: 'desc' } } },
    });
    return this.present(goal);
  }

  async archive(userId: string, id: string) {
    await this.findOwned(userId, id);
    const goal = await this.prisma.savingsGoal.update({
      where: { id },
      data: { status: SavingsGoalStatus.ARCHIVED },
      include: { contributions: { orderBy: { contributedAt: 'desc' } } },
    });
    return this.present(goal);
  }

  async listContributions(userId: string, goalId: string) {
    await this.findOwned(userId, goalId);
    const contributions = await this.prisma.savingsContribution.findMany({
      where: { userId, savingsGoalId: goalId },
      orderBy: [{ contributedAt: 'desc' }, { createdAt: 'desc' }],
    });
    return contributions.map((contribution) => this.presentContribution(contribution));
  }

  async addContribution(userId: string, goalId: string, dto: CreateContributionDto) {
    await this.findOwned(userId, goalId);
    if (dto.sourceAccountId) {
      const account = await this.prisma.account.findFirst({
        where: { id: dto.sourceAccountId, userId },
        select: { id: true },
      });
      if (!account) throw Errors.notFound('Source account not found');
    }
    // Deliberately does not touch accounts or transactions: source account is informational only.
    const contribution = await this.prisma.savingsContribution.create({
      data: {
        savingsGoalId: goalId,
        userId,
        amountMinor: BigInt(dto.amountMinor),
        contributedAt: parseDateOnly(dto.contributedAt),
        sourceAccountId: dto.sourceAccountId ?? null,
        note: dto.note,
        status: SavingsContributionStatus.CONFIRMED,
      },
    });
    const goal = await this.findOwned(userId, goalId);
    return {
      contribution: this.presentContribution(contribution),
      goal: await this.present(goal),
    };
  }

  async voidContribution(userId: string, goalId: string, contributionId: string) {
    await this.findOwned(userId, goalId);
    const contribution = await this.prisma.savingsContribution.findFirst({
      where: { id: contributionId, savingsGoalId: goalId, userId },
    });
    if (!contribution) throw Errors.notFound('Contribution not found');
    const updated =
      contribution.status === SavingsContributionStatus.VOIDED
        ? contribution
        : await this.prisma.savingsContribution.update({
            where: { id: contributionId },
            data: { status: SavingsContributionStatus.VOIDED },
          });
    const goal = await this.findOwned(userId, goalId);
    return {
      contribution: this.presentContribution(updated),
      goal: await this.present(goal),
    };
  }

  async progressForUser(userId: string, timeZoneOverride?: string) {
    const timeZone = timeZoneOverride ?? (await this.timeZoneFor(userId));
    const goals = await this.prisma.savingsGoal.findMany({
      where: { userId, status: SavingsGoalStatus.ACTIVE },
      include: { contributions: true },
      orderBy: { createdAt: 'asc' },
    });
    return Promise.all(goals.map((goal) => this.present(goal, timeZone)));
  }

  private async timeZoneFor(userId: string) {
    const prefs = await this.prisma.userPreference.findUnique({
      where: { userId },
      select: { timezone: true },
    });
    return prefs?.timezone ?? 'Asia/Jakarta';
  }

  private async findOwned(userId: string, id: string): Promise<GoalWithContributions> {
    const goal = await this.prisma.savingsGoal.findFirst({
      where: { id, userId },
      include: { contributions: { orderBy: { contributedAt: 'desc' } } },
    });
    if (!goal) throw Errors.notFound('Savings goal not found');
    return goal;
  }

  private async present(goal: GoalWithContributions, timeZoneOverride?: string) {
    const timeZone = timeZoneOverride ?? (await this.timeZoneFor(goal.userId));
    const today = localDateOnly(new Date(), timeZone);
    const target = Number(goal.targetAmountMinor);
    const confirmed = goal.contributions.filter(
      (item) => item.status === SavingsContributionStatus.CONFIRMED,
    );
    const totalConfirmed = confirmed.reduce((sum, item) => sum + Number(item.amountMinor), 0);
    const remaining = Math.max(0, target - totalConfirmed);
    const percentage = target > 0 ? Math.min(100, (totalConfirmed / target) * 100) : 0;

    let estimatedCompletionDate: string | null = null;
    let averageMonthlyRateMinor: number | null = null;
    if (confirmed.length > 0) {
      if (remaining <= 0) {
        estimatedCompletionDate = formatDateOnly(today);
      } else {
        const dates = confirmed.map((item) => parseDateOnly(item.contributedAt)).sort((a, b) => a.getTime() - b.getTime());
        const firstDate = dates[0];
        const windowDays = Math.min(90, Math.max(1, diffDays(today, firstDate) + 1));
        const cutoff = addDays(today, -(windowDays - 1));
        const recentTotal = confirmed
          .filter((item) => parseDateOnly(item.contributedAt) >= cutoff)
          .reduce((sum, item) => sum + Number(item.amountMinor), 0);
        const monthsActive = Math.max(1, windowDays / 30.44);
        const monthlyRate = recentTotal / monthsActive;
        if (monthlyRate > 0) {
          averageMonthlyRateMinor = Math.round(monthlyRate);
          const daysRemaining = Math.ceil((remaining / monthlyRate) * 30.44);
          estimatedCompletionDate = formatDateOnly(addDays(today, daysRemaining));
        }
      }
    }

    return {
      id: goal.id,
      name: goal.name,
      targetAmountMinor: goal.targetAmountMinor,
      currency: goal.currency,
      targetDate: goal.targetDate ? formatDateOnly(goal.targetDate) : null,
      icon: goal.icon,
      status: goal.status,
      createdAt: goal.createdAt,
      updatedAt: goal.updatedAt,
      progress: {
        totalConfirmedMinor: totalConfirmed,
        remainingMinor: remaining,
        percentage: Math.round(percentage * 100) / 100,
        reached: remaining === 0 && target > 0,
        confirmedContributionCount: confirmed.length,
        averageMonthlyRateMinor,
        estimatedCompletionDate,
      },
    };
  }

  private presentContribution(contribution: {
    id: string;
    savingsGoalId: string;
    amountMinor: bigint;
    contributedAt: Date;
    sourceAccountId: string | null;
    note: string | null;
    status: SavingsContributionStatus;
    createdAt: Date;
  }) {
    return {
      id: contribution.id,
      savingsGoalId: contribution.savingsGoalId,
      amountMinor: contribution.amountMinor,
      contributedAt: formatDateOnly(contribution.contributedAt),
      sourceAccountId: contribution.sourceAccountId,
      note: contribution.note,
      status: contribution.status,
      createdAt: contribution.createdAt,
    };
  }
}
