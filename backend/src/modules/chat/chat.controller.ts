import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';
import { ChatService } from './chat.service.js';

/**
 * Placeholder controller for M15 — AI chat/voice orchestration, transaction drafts, confirmation (TDD §6.12–6.13).
 * TODO(M15): replace this placeholder route with the real endpoint (TDD §7.2).
 */
@ApiTags('chat')
@Controller('chat')
export class ChatController {
  constructor(private readonly service: ChatService) {}

  @Get()
  @ApiOperation({ summary: '[PLACEHOLDER] chat module not implemented yet' })
  placeholder() {
    return this.service.getPlaceholder();
  }
}
