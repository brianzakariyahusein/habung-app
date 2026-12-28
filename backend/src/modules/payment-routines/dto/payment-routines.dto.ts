import { PaymentPeriod, PaymentRoutineStatus } from '@prisma/client';
import {
  IsBoolean,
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

export class CreatePaymentRoutineDto {
  @IsString()
  @MinLength(1)
  @MaxLength(120)
  name: string;

  @IsInt()
  @Min(1)
  @Max(9_000_000_000_000_000)
  amountMinor: number;

  @IsOptional()
  @IsString()
  @MinLength(3)
  @MaxLength(3)
  currency?: string;

  @IsEnum(PaymentPeriod)
  periodType: PaymentPeriod;

  @Matches(DATE_ONLY, { message: 'startDate must be YYYY-MM-DD' })
  startDate: string;

  @IsOptional()
  @IsUUID()
  categoryId?: string;

  @IsOptional()
  @IsBoolean()
  reminder7dEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  reminder1dEnabled?: boolean;
}

export class UpdatePaymentRoutineDto {
  @IsOptional()
  @IsString()
  @MinLength(1)
  @MaxLength(120)
  name?: string;

  @IsOptional()
  @IsInt()
  @Min(1)
  @Max(9_000_000_000_000_000)
  amountMinor?: number;

  @IsOptional()
  @IsEnum(PaymentPeriod)
  periodType?: PaymentPeriod;

  @IsOptional()
  @Matches(DATE_ONLY, { message: 'startDate must be YYYY-MM-DD' })
  startDate?: string;

  @IsOptional()
  @IsUUID()
  categoryId?: string;

  @IsOptional()
  @IsBoolean()
  reminder7dEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  reminder1dEnabled?: boolean;

  @IsOptional()
  @IsEnum(PaymentRoutineStatus)
  status?: PaymentRoutineStatus;
}

export class UpdatePaymentRoutinePreferencesDto {
  @IsOptional()
  @IsBoolean()
  paymentRoutinesEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  reminder7dEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  reminder1dEnabled?: boolean;
}

export class AcceptRoutineSuggestionDto {
  @IsOptional()
  @IsString()
  @MinLength(1)
  @MaxLength(120)
  name?: string;

  @IsOptional()
  @IsEnum(PaymentPeriod)
  periodType?: PaymentPeriod;

  @IsOptional()
  @IsUUID()
  categoryId?: string;
}
