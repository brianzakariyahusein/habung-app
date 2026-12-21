import { Injectable } from '@nestjs/common';

/**
 * IngestionService — placeholder.
 *
 * Reference: M4 — notification & email ingestion pipeline, parsing, dedupe (TDD §6.3–6.5).
 * TODO: implement domain logic here (not in the controller).
 */
@Injectable()
export class IngestionService {
  getPlaceholder() {
    return {
      module: 'ingestion',
      status: 'placeholder',
      todo: 'notification & email ingestion pipeline, parsing, dedupe (TDD §6.3–6.5)',
    };
  }

  // Note: the extraction/decision parser for notifications & email is already available
  // in ./parsers (integrated from branch testing/harness-extract) along with its unit tests.
  // TODO(M4): connect the parser to Prisma ingestion_events, dedupe, and BullMQ.
}
