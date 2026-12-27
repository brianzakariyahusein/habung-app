import {
  Body,
  Controller,
  Get,
  HttpCode,
  HttpStatus,
  Param,
  Post,
  Query,
  UploadedFile,
  UseGuards,
  UseInterceptors,
} from '@nestjs/common';
import { FileInterceptor } from '@nestjs/platform-express';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { resolveUploadMaxBytes } from '../../config/upload-limit';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { UploadedFileLike } from '../attachments/attachments.service';
import { ListHistoricalQueryDto, UploadHistoricalImportDto } from './dto/imports.dto';
import { ImportsService } from './imports.service';

@Controller()
@UseGuards(JwtAuthGuard)
export class ImportsController {
  constructor(private readonly importsService: ImportsService) {}

  @Post('imports')
  @UseInterceptors(FileInterceptor('file', { limits: { fileSize: resolveUploadMaxBytes(), files: 1 } }))
  upload(
    @CurrentUser() user: AuthenticatedUser,
    @UploadedFile() file: UploadedFileLike | undefined,
    @Body() dto: UploadHistoricalImportDto,
  ) {
    return this.importsService.upload(user.id, file, dto);
  }

  @Get('imports/:id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.importsService.get(user.id, id);
  }

  @Post('imports/:id/commit')
  @HttpCode(HttpStatus.OK)
  commit(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.importsService.commit(user.id, id);
  }

  @Get('historical-transactions')
  listHistorical(
    @CurrentUser() user: AuthenticatedUser,
    @Query() query: ListHistoricalQueryDto,
  ) {
    return this.importsService.listHistorical(user.id, query);
  }
}
