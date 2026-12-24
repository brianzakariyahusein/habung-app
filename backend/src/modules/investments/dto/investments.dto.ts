import { AssetType } from '@prisma/client';
import {
  IsEnum,
  IsIn,
  IsInt,
  IsISO8601,
  IsNumber,
  IsOptional,
  IsString,
  IsUUID,
  Max,
  MaxLength,
  Min,
} from 'class-validator';

export class ListInstrumentsDto {
  @IsOptional()
  @IsEnum(AssetType)
  assetType?: AssetType;

  @IsOptional()
  @IsString()
  @MaxLength(100)
  search?: string;
}

export class CreateInvestmentTransactionDto {
  @IsUUID()
  instrumentId: string;

  @IsIn(['BUY', 'SELL'])
  side: 'BUY' | 'SELL';

  @IsOptional()
  @IsInt()
  @Min(1)
  @Max(9_000_000_000_000_000)
  amountMinor?: number;

  @IsOptional()
  @IsNumber({ maxDecimalPlaces: 8 })
  @Min(0.00000001)
  quantity?: number;

  @IsISO8601()
  occurredAt: string;

  @IsOptional()
  @IsString()
  @MaxLength(500)
  note?: string;

  @IsOptional()
  @IsUUID()
  clientMutationId?: string;
}

export class ListInvestmentTransactionsDto {
  @IsOptional()
  @IsString()
  cursor?: string;

  @IsOptional()
  @IsInt()
  @Min(1)
  @Max(100)
  limit?: number;

  @IsOptional()
  @IsUUID()
  instrumentId?: string;

  @IsOptional()
  @IsEnum(['BUY', 'SELL'])
  side?: 'BUY' | 'SELL';
}

export class InstrumentHistoryQueryDto {
  @IsOptional()
  @IsString()
  period?: '1H' | '1M' | '3M' | '1T' | 'ALL';
}

export class QuotesQueryDto {
  @IsOptional()
  @IsString()
  instrumentIds?: string;

  @IsOptional()
  @IsString()
  symbols?: string;
}
