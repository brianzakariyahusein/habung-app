import { Injectable } from '@nestjs/common';

/**
 * SavingsService — placeholder.
 *
 * Reference: M9 — savings goals & contributions, tracking only (TDD §6.8).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class SavingsService {
  getPlaceholder() {
    return {
      module: 'savings',
      status: 'placeholder',
      todo: 'savings goals & contributions, tracking only (TDD §6.8)',
    };
  }

  // TODO(M9): implement the service.
}
