import {
  Body,
  Controller,
  Delete,
  Get,
  HttpCode,
  HttpStatus,
  Param,
  Post,
  UploadedFile,
  UseGuards,
  UseInterceptors,
} from '@nestjs/common';
import { FileInterceptor } from '@nestjs/platform-express';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { resolveUploadMaxBytes } from '../../config/upload-limit';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { AttachmentsService, UploadedFileLike } from './attachments.service';
import { ExtractReceiptDto, LinkAttachmentDto } from './dto/attachments.dto';

@Controller()
@UseGuards(JwtAuthGuard)
export class AttachmentsController {
  constructor(private readonly attachmentsService: AttachmentsService) {}

  @Post('attachments')
  @UseInterceptors(FileInterceptor('file', { limits: { fileSize: resolveUploadMaxBytes(), files: 1 } }))
  upload(
    @CurrentUser() user: AuthenticatedUser,
    @UploadedFile() file: UploadedFileLike | undefined,
  ) {
    return this.attachmentsService.upload(user.id, file);
  }

  @Get('attachments/:id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.attachmentsService.get(user.id, id);
  }

  @Delete('attachments/:id')
  remove(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.attachmentsService.remove(user.id, id);
  }

  @Post('receipts/extract')
  @HttpCode(HttpStatus.OK)
  extractReceipt(@CurrentUser() user: AuthenticatedUser, @Body() dto: ExtractReceiptDto) {
    return this.attachmentsService.extractReceipt(user.id, dto.ocrText, dto.attachmentId);
  }

  @Post('transactions/:id/attachments')
  @HttpCode(HttpStatus.OK)
  link(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') transactionId: string,
    @Body() dto: LinkAttachmentDto,
  ) {
    return this.attachmentsService.linkToTransaction(user.id, transactionId, dto.attachmentId);
  }
}
