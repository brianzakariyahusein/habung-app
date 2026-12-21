import { Injectable } from '@nestjs/common';

/**
 * TransfersService — placeholder.
 *
 * Reference: M3 — internal transfers & cash withdrawals as paired ledger rows (TDD §6.1–6.2).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class TransfersService {
  getPlaceholder() {
    return {
      module: 'transfers',
      status: 'placeholder',
      todo: 'internal transfers & cash withdrawals as paired ledger rows (TDD §6.1–6.2)',
    };
  }

  // TODO(M3): implement the service.
}
