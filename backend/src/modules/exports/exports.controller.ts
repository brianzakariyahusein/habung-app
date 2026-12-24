import {
  Body,
  Controller,
  Get,
  HttpCode,
  HttpStatus,
  Param,
  Post,
  Query,
  UseGuards,
} from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { CreateExportDto, ListExportsQueryDto } from './dto/exports.dto';
import { ExportsService } from './exports.service';

@Controller('exports')
@UseGuards(JwtAuthGuard)
export class ExportsController {
  constructor(private readonly exportsService: ExportsService) {}

  @Post()
  create(@CurrentUser() user: AuthenticatedUser, @Body() dto: CreateExportDto) {
    return this.exportsService.create(user.id, dto);
  }

  @Get()
  list(@CurrentUser() user: AuthenticatedUser, @Query() query: ListExportsQueryDto) {
    return this.exportsService.list(user.id, query);
  }

  @Get(':id')
  get(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.exportsService.get(user.id, id);
  }

  @Post(':id/download-url')
  @HttpCode(HttpStatus.OK)
  downloadUrl(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.exportsService.downloadUrl(user.id, id);
  }
}
