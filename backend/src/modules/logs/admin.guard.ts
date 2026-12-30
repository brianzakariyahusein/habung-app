import { CanActivate, ExecutionContext, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { Errors } from '../../common/errors';

@Injectable()
export class AdminGuard implements CanActivate {
  constructor(private readonly config: ConfigService) {}

  canActivate(context: ExecutionContext): boolean {
    const request = context.switchToHttp().getRequest<{ user?: { email?: string } }>();
    const email = request.user?.email?.trim().toLowerCase() ?? '';
    const admins = (this.config.get<string[]>('admin.emails') ?? []).map((item) => item.toLowerCase());
    if (!email || !admins.includes(email)) {
      throw Errors.forbidden('Admin access required');
    }
    return true;
  }
}
