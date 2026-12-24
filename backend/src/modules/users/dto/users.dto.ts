import {
  IsBoolean,
  IsEnum,
  IsInt,
  IsISO8601,
  IsObject,
  IsOptional,
  IsString,
  IsUUID,
  Matches,
  Max,
  MaxLength,
  Min,
  MinLength,
} from 'class-validator';
import { ReminderType, Theme, WeekStart } from '@prisma/client';

export class UpdateProfileDto {
  @IsOptional()
  @IsString()
  @MinLength(2)
  @MaxLength(120)
  fullName?: string;

  @IsOptional()
  @IsString()
  @MaxLength(500)
  avatarStorageKey?: string;

  @IsOptional()
  @IsISO8601()
  onboardingCompletedAt?: string;

  @IsOptional()
  @IsString()
  @MaxLength(160)
  residenceLocation?: string;

  @IsOptional()
  @IsString()
  @MaxLength(1000)
  dailyNeedsNotes?: string;

  @IsOptional()
  @IsString()
  @MaxLength(1000)
  spendingHabitsNotes?: string;

  @IsOptional()
  @IsObject()
  financialPreferences?: Record<string, unknown>;
}

export class UpdatePreferencesDto {
  @IsOptional()
  @IsString()
  @MaxLength(64)
  timezone?: string;

  @IsOptional()
  @IsString()
  @MaxLength(10)
  language?: string;

  @IsOptional()
  @Matches(/^[A-Z]{3}$/)
  currency?: string;

  @IsOptional()
  @IsEnum(WeekStart)
  weekStart?: WeekStart;

  @IsOptional()
  @IsInt()
  @Min(1)
  @Max(28)
  budgetMonthStartDay?: number;

  @IsOptional()
  @IsString()
  @MaxLength(20)
  dateFormat?: string;

  @IsOptional()
  @IsEnum(Theme)
  theme?: Theme;

  @IsOptional()
  @IsString()
  @MaxLength(30)
  homePage?: string;

  @IsOptional()
  @IsBoolean()
  hideBalance?: boolean;

  @IsOptional()
  @IsBoolean()
  usageAnalyticsEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  personalizationEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  aiHomeSuggestionsEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  weeklyAiSummaryEnabled?: boolean;

  @IsOptional()
  @IsBoolean()
  paymentRoutinesEnabled?: boolean;
}

export class UpdateReminderPreferenceDto {
  @IsEnum(ReminderType)
  type: ReminderType;

  @IsOptional()
  @IsBoolean()
  enabled?: boolean;

  @IsOptional()
  @Matches(/^([01]\d|2[0-3]):[0-5]\d$/)
  preferredTime?: string;
}

export class CreateDeviceDto {
  @IsString()
  @MinLength(1)
  @MaxLength(100)
  deviceName: string;

  @IsOptional()
  @IsString()
  @MaxLength(30)
  platform?: string;

  @IsOptional()
  @IsString()
  @MaxLength(512)
  fcmToken?: string;
}

export class DeviceIdParamDto {
  @IsUUID()
  id: string;
}
