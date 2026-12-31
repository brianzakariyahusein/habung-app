import { CanActivate, ExecutionContext, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { JwtService } from '@nestjs/jwt';
import { UserStatus } from '@prisma/client';
import { Request } from 'express';
import { Errors } from '../../common/errors';
import { PrismaService } from '../../prisma/prisma.service';

interface AccessPayload {
  sub: string;
  email: string;
  typ: string;
}

@Injectable()
export class JwtAuthGuard implements CanActivate {
  private readonly userCache = new Map<
    string,
    { user: { id: string; email: string }; expiresAt: number }
  >();

  constructor(
    private readonly jwt: JwtService,
    private readonly config: ConfigService,
    private readonly prisma: PrismaService,
  ) {}

  async canActivate(context: ExecutionContext): Promise<boolean> {
    const request = context.switchToHttp().getRequest<Request & { user?: { id: string; email: string } }>();
    const header = request.headers.authorization;
    if (!header?.startsWith('Bearer ')) throw Errors.unauthorized();
    const token = header.slice('Bearer '.length).trim();
    try {
      const payload = await this.jwt.verifyAsync<AccessPayload>(token, {
        secret: this.config.get<string>('jwt.accessSecret'),
      });
      if (payload.typ !== 'access' || !payload.sub) throw new Error('invalid token type');
      const cached = this.userCache.get(payload.sub);
      let user = cached && cached.expiresAt > Date.now() ? cached.user : null;

      if (!user) {
        user = await this.prisma.user.findFirst({
          where: { id: payload.sub, status: UserStatus.ACTIVE },
          select: { id: true, email: true },
        });
        if (!user) throw new Error('user not active');

        if (this.userCache.size >= 500) this.userCache.clear();
        this.userCache.set(payload.sub, { user, expiresAt: Date.now() + 30_000 });
      }

      request.user = user;
      return true;
    } catch {
      throw Errors.unauthorized('Access token is missing, invalid, or expired');
    }
  }
}
