import { Injectable } from '@nestjs/common';

/**
 * TransactionsService — placeholder.
 *
 * Reference: M3 — income/expense, pending review, audit, balance ledger (TDD §6.1, §7.2).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class TransactionsService {
  getPlaceholder() {
    return {
      module: 'transactions',
      status: 'placeholder',
      todo: 'income/expense, pending review, audit, balance ledger (TDD §6.1, §7.2)',
    };
  }

  // TODO(M3): implement the service.
}
