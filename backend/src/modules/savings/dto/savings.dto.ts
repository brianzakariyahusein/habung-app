import { SavingsGoalStatus } from '@prisma/client';
import {
  IsEnum,
  IsInt,
  IsOptional,
  IsString,
  IsUUID,
  Matches,
  Max,
  MaxLength,
  Min,
  MinLength,
} from 'class-validator';

const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/;

export class CreateSavingsGoalDto {
  @IsString()
  @MinLength(1)
  @MaxLength(120)
  name: string;

  @IsInt()
  @Min(1)
  @Max(9_000_000_000_000_000)
  targetAmountMinor: number;

  @IsOptional()
  @Matches(DATE_ONLY, { message: 'targetDate must be YYYY-MM-DD' })
  targetDate?: string;

  @IsString()
  @MaxLength(60)
  icon: string;

  @IsOptional()
  @IsString()
  @MinLength(3)
  @MaxLength(3)
  currency?: string;
}

export class UpdateSavingsGoalDto {
  @IsOptional()
  @IsString()
  @MinLength(1)
  @MaxLength(120)
  name?: string;

  @IsOptional()
  @IsInt()
  @Min(1)
  @Max(9_000_000_000_000_000)
  targetAmountMinor?: number;

  @IsOptional()
  @Matches(DATE_ONLY, { message: 'targetDate must be YYYY-MM-DD' })
  targetDate?: string;

  @IsOptional()
  @IsString()
  @MaxLength(60)
  icon?: string;

  @IsOptional()
  @IsEnum(SavingsGoalStatus)
  status?: SavingsGoalStatus;
}

export class CreateContributionDto {
  @IsInt()
  @Min(1)
  @Max(9_000_000_000_000_000)
  amountMinor: number;

  @Matches(DATE_ONLY, { message: 'contributedAt must be YYYY-MM-DD' })
  contributedAt: string;

  @IsOptional()
  @IsUUID()
  sourceAccountId?: string;

  @IsOptional()
  @IsString()
  @MaxLength(500)
  note?: string;
}
