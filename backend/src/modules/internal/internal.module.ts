import { Module } from '@nestjs/common';
import { IntegrationsModule } from '../integrations/integrations.module';
import { InternalController } from './internal.controller';

@Module({
  imports: [IntegrationsModule],
  controllers: [InternalController],
})
export class InternalModule {}
