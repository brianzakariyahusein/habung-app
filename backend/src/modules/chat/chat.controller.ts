import {
  Body,
  Controller,
  Get,
  Headers,
  HttpCode,
  HttpStatus,
  Param,
  Post,
  Req,
  UseGuards,
} from '@nestjs/common';
import { Request } from 'express';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { IdempotencyService } from '../../common/idempotency.service';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { ChatService } from './chat.service';
import {
  ConfirmChatDraftDto,
  CreateChatSessionDto,
  SendChatMessageDto,
  TranscribeSpeechDto,
} from './dto/chat.dto';

@Controller()
@UseGuards(JwtAuthGuard)
export class ChatController {
  constructor(
    private readonly chatService: ChatService,
    private readonly idempotency: IdempotencyService,
  ) {}

  @Get('chat/sessions')
  listSessions(@CurrentUser() user: AuthenticatedUser) {
    return this.chatService.listSessions(user.id);
  }

  @Post('chat/sessions')
  createSession(@CurrentUser() user: AuthenticatedUser, @Body() _dto: CreateChatSessionDto) {
    return this.chatService.createSession(user.id);
  }

  @Get('chat/sessions/:id/messages')
  getMessages(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.chatService.getSessionMessages(user.id, id);
  }

  @Post('chat/messages')
  @HttpCode(HttpStatus.OK)
  sendMessage(
    @CurrentUser() user: AuthenticatedUser,
    @Body() dto: SendChatMessageDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.chatService.sendMessage(user.id, dto),
    );
  }

  @Post('chat/messages/:id/confirm')
  @HttpCode(HttpStatus.OK)
  confirmDraft(
    @CurrentUser() user: AuthenticatedUser,
    @Param('id') id: string,
    @Body() dto: ConfirmChatDraftDto,
    @Headers('idempotency-key') key: string | undefined,
    @Req() req: Request,
  ) {
    return this.idempotency.run(user.id, key, req.method, req.path, dto, () =>
      this.chatService.confirmDraft(user.id, id, dto),
    );
  }

  @Post('chat/messages/:id/discard')
  @HttpCode(HttpStatus.OK)
  discardDraft(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.chatService.discardDraft(user.id, id);
  }

  @Post('speech/transcribe')
  @HttpCode(HttpStatus.OK)
  transcribe(@Body() _dto: TranscribeSpeechDto) {
    return this.chatService.speechTranscribe();
  }
}
