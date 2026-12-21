import { Controller, Get } from '@nestjs/common';
import { ApiOperation, ApiTags } from '@nestjs/swagger';

@ApiTags('health')
@Controller('health')
export class HealthController {
  @Get()
  @ApiOperation({ summary: 'Liveness check for the backend API' })
  check() {
    return {
      status: 'ok',
      service: 'habung-backend',
      timestamp: new Date().toISOString(),
    };
  }
}
