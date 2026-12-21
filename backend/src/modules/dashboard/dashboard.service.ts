import { Injectable } from '@nestjs/common';

/**
 * DashboardService — placeholder.
 *
 * Reference: M10 — Beranda aggregate, summary, categories, cash flow (TDD §6.9).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class DashboardService {
  getPlaceholder() {
    return {
      module: 'dashboard',
      status: 'placeholder',
      todo: 'Beranda aggregate, summary, categories, cash flow (TDD §6.9)',
    };
  }

  // TODO(M10): implement the service.
}
