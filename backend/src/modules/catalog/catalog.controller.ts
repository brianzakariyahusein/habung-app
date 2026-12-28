import { Controller, Get } from '@nestjs/common';
import { DEFAULT_EMAIL_DOMAINS, DEFAULT_NOTIFICATION_PACKAGES, INSTITUTION_CATALOG } from '../../common/catalog';
import { PARSER_VERSION } from '../ingestion/parser/extract';

@Controller()
export class CatalogController {
  @Get('catalogs/institutions')
  institutions() {
    return { data: INSTITUTION_CATALOG };
  }

  @Get('notification-sources')
  notificationSources() {
    return {
      packageNames: DEFAULT_NOTIFICATION_PACKAGES,
      emailDomains: DEFAULT_EMAIL_DOMAINS,
      parserVersion: PARSER_VERSION,
    };
  }
}
