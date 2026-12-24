import { IsEmail, IsISO8601, IsOptional, IsString, MaxLength, MinLength } from 'class-validator';

export class NotificationIngestionDto {
  @IsString()
  @MinLength(1)
  @MaxLength(200)
  packageName: string;

  @IsString()
  @MinLength(1)
  @MaxLength(300)
  notificationKeyHash: string;

  @IsOptional()
  @IsString()
  @MaxLength(200)
  title?: string;

  @IsOptional()
  @IsString()
  @MaxLength(4000)
  text?: string;

  @IsOptional()
  @IsString()
  @MaxLength(4000)
  bigText?: string;

  @IsOptional()
  @IsString()
  @MaxLength(500)
  subText?: string;

  @IsOptional()
  @IsISO8601()
  postTime?: string;
}

export class EmailIngestionDto {
  @IsEmail()
  sender: string;

  @IsOptional()
  @IsString()
  @MaxLength(500)
  subject?: string;

  @IsOptional()
  @IsString()
  @MaxLength(20000)
  body?: string;

  @IsOptional()
  @IsISO8601()
  receivedAt?: string;

  @IsOptional()
  @IsString()
  @MaxLength(300)
  messageId?: string;
}
