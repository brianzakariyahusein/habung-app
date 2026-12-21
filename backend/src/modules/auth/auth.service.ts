import { Injectable } from '@nestjs/common';

/**
 * AuthService — placeholder.
 *
 * Reference: M1 — register/login/refresh/logout (TDD §7.2).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class AuthService {
  getPlaceholder() {
    return {
      module: 'auth',
      status: 'placeholder',
      todo: 'register/login/refresh/logout (TDD §7.2)',
    };
  }

  // TODO(M1): implement the service.
}
