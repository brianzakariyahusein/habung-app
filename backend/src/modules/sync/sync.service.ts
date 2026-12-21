import { Injectable } from '@nestjs/common';

/**
 * SyncService — placeholder.
 *
 * Reference: M12 — offline pull/push sync & idempotency (TDD §8.2).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class SyncService {
  getPlaceholder() {
    return {
      module: 'sync',
      status: 'placeholder',
      todo: 'offline pull/push sync & idempotency (TDD §8.2)',
    };
  }

  // TODO(M12): implement the service.
}
