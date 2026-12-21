import { Injectable } from '@nestjs/common';

/**
 * CategoriesService — placeholder.
 *
 * Reference: M7 — system/custom categories, categorization feedback & learned rules (TDD §6.6).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class CategoriesService {
  getPlaceholder() {
    return {
      module: 'categories',
      status: 'placeholder',
      todo: 'system/custom categories, categorization feedback & learned rules (TDD §6.6)',
    };
  }

  // TODO(M7): implement the service.
}
