import { Injectable } from '@nestjs/common';

/**
 * SubscriptionsService — placeholder.
 *
 * Reference: M13 — subscriptions CRUD, suggestions & 7d/1d due reminders (TDD §6.14).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class SubscriptionsService {
  getPlaceholder() {
    return {
      module: 'subscriptions',
      status: 'placeholder',
      todo: 'subscriptions CRUD, suggestions & 7d/1d due reminders (TDD §6.14)',
    };
  }

  // TODO(M13): implement the service.
}
