import { Injectable } from '@nestjs/common';

/**
 * AccountsService — placeholder.
 *
 * Reference: M2 — multiple accounts, wallet-card metadata, initial balance (TDD §6.1).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class AccountsService {
  getPlaceholder() {
    return {
      module: 'accounts',
      status: 'placeholder',
      todo: 'multiple accounts, wallet-card metadata, initial balance (TDD §6.1)',
    };
  }

  // TODO(M2): implement the service.
}
