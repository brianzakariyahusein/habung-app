import { Injectable } from '@nestjs/common';

/**
 * InvestmentsService — placeholder.
 *
 * Reference: M14 — holdings, valuations, funding/withdrawal transfers (TDD §6.15).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class InvestmentsService {
  getPlaceholder() {
    return {
      module: 'investments',
      status: 'placeholder',
      todo: 'holdings, valuations, funding/withdrawal transfers (TDD §6.15)',
    };
  }

  // TODO(M14): implement the service.
}
