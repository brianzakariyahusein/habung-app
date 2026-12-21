import { Injectable } from '@nestjs/common';

/**
 * InsightsService — placeholder.
 *
 * Reference: M11 — AI insights & budget recommendations + investment-advice guardrail (TDD §6.10, §6.16).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class InsightsService {
  getPlaceholder() {
    return {
      module: 'insights',
      status: 'placeholder',
      todo: 'AI insights & budget recommendations + investment-advice guardrail (TDD §6.10, §6.16)',
    };
  }

  // TODO(M11): implement the service.
}
