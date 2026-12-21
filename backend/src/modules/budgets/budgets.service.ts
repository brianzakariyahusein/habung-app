import { Injectable } from '@nestjs/common';

/**
 * BudgetsService — placeholder.
 *
 * Reference: M8 — budget plans, per-category budgets, status & alerts (TDD §6.7).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class BudgetsService {
  getPlaceholder() {
    return {
      module: 'budgets',
      status: 'placeholder',
      todo: 'budget plans, per-category budgets, status & alerts (TDD §6.7)',
    };
  }

  // TODO(M8): implement the service.
}
