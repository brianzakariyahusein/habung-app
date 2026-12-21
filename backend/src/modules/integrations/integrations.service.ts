import { Injectable } from '@nestjs/common';

/**
 * IntegrationsService — placeholder.
 *
 * Reference: M4 — Gmail OAuth connect/callback/sync/disconnect (TDD §6.3.2).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class IntegrationsService {
  getPlaceholder() {
    return {
      module: 'integrations',
      status: 'placeholder',
      todo: 'Gmail OAuth connect/callback/sync/disconnect (TDD §6.3.2)',
    };
  }

  // TODO(M4): implement the service.
}
