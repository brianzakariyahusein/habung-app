import { Injectable } from '@nestjs/common';

/**
 * RemindersService — placeholder.
 *
 * Reference: M11 — reminder/notification preferences & delivery dedupe (TDD §6.11).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class RemindersService {
  getPlaceholder() {
    return {
      module: 'reminders',
      status: 'placeholder',
      todo: 'reminder/notification preferences & delivery dedupe (TDD §6.11)',
    };
  }

  // TODO(M11): implement the service.
}
