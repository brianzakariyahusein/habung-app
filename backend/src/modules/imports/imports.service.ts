import { Injectable } from '@nestjs/common';

/**
 * ImportsService — placeholder.
 *
 * Reference: M6 — historical CSV import, analysis-only, never touches ledger (TDD §6.3.4).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class ImportsService {
  getPlaceholder() {
    return {
      module: 'imports',
      status: 'placeholder',
      todo: 'historical CSV import, analysis-only, never touches ledger (TDD §6.3.4)',
    };
  }

  // TODO(M6): implement the service.
}
