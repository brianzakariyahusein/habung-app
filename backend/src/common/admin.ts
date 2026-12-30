import { ConfigService } from '@nestjs/config';

export function isAdminEmail(config: ConfigService, email?: string | null): boolean {
  if (!email) return false;
  const admins = config.get<string[]>('admin.emails') ?? [];
  return admins.includes(email.trim().toLowerCase());
}
