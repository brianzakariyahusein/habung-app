import { IsOptional, IsString, IsUUID, MaxLength } from 'class-validator';

export class ExtractReceiptDto {
  @IsString()
  @MaxLength(20000)
  ocrText: string;

  @IsOptional()
  @IsUUID()
  attachmentId?: string;
}

export class LinkAttachmentDto {
  @IsUUID()
  attachmentId: string;
}
