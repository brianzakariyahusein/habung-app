import { Controller, Get } from '@nestjs/common';

@Controller()
export class RootController {
  @Get()
  root() {
    return {
      name: 'Habung API',
      status: 'ok',
      version: 'v1',
      health: '/v1/health',
    };
  }
}
