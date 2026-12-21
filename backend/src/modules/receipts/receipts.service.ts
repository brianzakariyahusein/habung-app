import { Injectable } from '@nestjs/common';

/**
 * ReceiptsService — placeholder.
 *
 * Reference: M5 — receipt OCR extraction & attachments (TDD §6.3.3).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class ReceiptsService {
  getPlaceholder() {
    return {
      module: 'receipts',
      status: 'placeholder',
      todo: 'receipt OCR extraction & attachments (TDD §6.3.3)',
    };
  }

  // TODO(M5): implement the service.
}
