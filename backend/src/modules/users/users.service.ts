import { Injectable } from '@nestjs/common';

/**
 * UsersService — placeholder.
 *
 * Reference: M1 — profile, onboarding personalization, preferences (TDD §7.2).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class UsersService {
  getPlaceholder() {
    return {
      module: 'users',
      status: 'placeholder',
      todo: 'profile, onboarding personalization, preferences (TDD §7.2)',
    };
  }

  // TODO(M1): implement the service.
}
