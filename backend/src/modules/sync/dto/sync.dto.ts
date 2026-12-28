import { Type } from 'class-transformer';
import {
  IsEnum,
  IsInt,
  IsObject,
  IsOptional,
  IsString,
  IsUUID,
  Min,
  ValidateNested,
} from 'class-validator';

export const SYNC_ENTITIES = [
  'TRANSACTION',
  'TRANSFER',
  'ACCOUNT',
  'CATEGORY',
  'BUDGET',
  'SAVINGS_GOAL',
  'SAVINGS_CONTRIBUTION',
  'PAYMENT_ROUTINE',
  'INVESTMENT_TRANSACTION',
] as const;
export type SyncEntity = (typeof SYNC_ENTITIES)[number];

export const SYNC_OPERATIONS = ['CREATE', 'UPDATE', 'DELETE'] as const;
export type SyncOperation = (typeof SYNC_OPERATIONS)[number];

export class SyncMutationDto {
  @IsUUID()
  clientMutationId: string;

  @IsEnum(SYNC_ENTITIES)
  entity: SyncEntity;

  @IsEnum(SYNC_OPERATIONS)
  operation: SyncOperation;

  @IsOptional()
  @IsUUID()
  entityId?: string;

  @IsOptional()
  @IsObject()
  payload?: Record<string, unknown>;

  @IsOptional()
  @IsInt()
  @Min(1)
  version?: number;
}

export class SyncPushDto {
  @Type(() => SyncMutationDto)
  @ValidateNested({ each: true })
  mutations: SyncMutationDto[];
}

export class SyncPullQueryDto {
  @IsOptional()
  @IsString()
  cursor?: string;
}
