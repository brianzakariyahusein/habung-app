import { Injectable } from '@nestjs/common';

/**
 * ChatService — placeholder.
 *
 * Reference: M15 — AI chat/voice orchestration, transaction drafts, confirmation (TDD §6.12–6.13).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class ChatService {
  getPlaceholder() {
    return {
      module: 'chat',
      status: 'placeholder',
      todo: 'AI chat/voice orchestration, transaction drafts, confirmation (TDD §6.12–6.13)',
    };
  }

  // TODO(M15): implement the service.
}
