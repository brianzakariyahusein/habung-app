import { HttpStatus, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { JwtService } from '@nestjs/jwt';
import { Prisma, ReminderType, User, UserStatus } from '@prisma/client';
import * as argon2 from 'argon2';
import { OAuth2Client } from 'google-auth-library';
import { createHash, randomBytes } from 'node:crypto';
import { isAdminEmail } from '../../common/admin';
import { ApiError, Errors } from '../../common/errors';
import { addDuration, parseDurationToSeconds } from '../../common/utils/duration';
import { isValidPhoneNumber, normalizeEmail, normalizePhoneNumber } from '../../common/utils/phone';
import { PrismaService } from '../../prisma/prisma.service';
import { GoogleAuthDto, LoginDto, LogoutDto, RefreshDto, RegisterDto } from './dto/auth.dto';

@Injectable()
export class AuthService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly jwt: JwtService,
    private readonly config: ConfigService,
  ) {}

  async register(dto: RegisterDto) {
    const email = normalizeEmail(dto.email);
    const phoneNumber = normalizePhoneNumber(dto.phoneNumber);
    if (!isValidPhoneNumber(phoneNumber)) {
      throw Errors.validation('Invalid phone number; use Indonesian or E.164 format');
    }
    const passwordHash = await argon2.hash(dto.password, {
      type: argon2.argon2id,
      memoryCost: 19456,
      timeCost: 2,
      parallelism: 1,
    });

    try {
      const user = await this.prisma.$transaction(async (tx) => {
        const created = await tx.user.create({
          data: { email, phoneNumber, passwordHash, status: UserStatus.ACTIVE },
        });
        await tx.userProfile.create({ data: { userId: created.id, fullName: dto.fullName.trim() } });
        await tx.userPreference.create({ data: { userId: created.id } });
        await tx.reminderPreference.createMany({
          data: Object.values(ReminderType).map((type) => ({ userId: created.id, type, enabled: true })),
        });
        return created;
      });
      const deviceId = await this.ensureDevice(user.id, dto.deviceName, dto.platform);
      return this.buildAuthResponse(user, deviceId);
    } catch (error) {
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') {
        throw Errors.conflict('Email or phone number is already registered', 'ACCOUNT_ALREADY_EXISTS');
      }
      throw error;
    }
  }

  async login(dto: LoginDto) {
    const identifier = dto.identifier.trim();
    const isEmail = identifier.includes('@');
    const email = isEmail ? normalizeEmail(identifier) : undefined;
    const phoneNumber = isEmail ? undefined : normalizePhoneNumber(identifier);
    const user = await this.prisma.user.findFirst({
      where: isEmail
        ? { email, status: UserStatus.ACTIVE }
        : { phoneNumber, status: UserStatus.ACTIVE },
    });
    if (!user?.passwordHash) throw Errors.unauthorized('Invalid credentials');
    const valid = await argon2.verify(user.passwordHash, dto.password).catch(() => false);
    if (!valid) throw Errors.unauthorized('Invalid credentials');
    const deviceId = await this.ensureDevice(user.id, dto.deviceName, dto.platform);
    return this.buildAuthResponse(user, deviceId);
  }

  async loginWithGoogle(dto: GoogleAuthDto) {
    const clientId = this.config.get<string>('google.signInClientId');
    if (!clientId) {
      throw new ApiError('GOOGLE_SIGN_IN_NOT_CONFIGURED', HttpStatus.SERVICE_UNAVAILABLE, 'Google Sign-In is not configured');
    }
    let payload: { sub?: string; email?: string; email_verified?: boolean; name?: string } | undefined;
    try {
      const client = new OAuth2Client(clientId);
      const ticket = await client.verifyIdToken({ idToken: dto.idToken, audience: clientId });
      payload = ticket.getPayload();
    } catch {
      throw Errors.unauthorized('Google ID token is invalid');
    }
    if (!payload?.sub || !payload.email) throw Errors.unauthorized('Google ID token has no email');
    if (!payload.email_verified) throw Errors.unauthorized('Google email is not verified');
    const email = normalizeEmail(payload.email);

    const user = await this.prisma.$transaction(async (tx) => {
      let existing = await tx.user.findUnique({ where: { googleSubject: payload.sub } });
      if (existing) return existing;
      existing = await tx.user.findUnique({ where: { email } });
      if (existing) {
        if (existing.googleSubject && existing.googleSubject !== payload.sub) {
          throw Errors.conflict('Email is linked to a different Google account', 'GOOGLE_ACCOUNT_CONFLICT');
        }
        return tx.user.update({
          where: { id: existing.id },
          data: { googleSubject: payload.sub, googleEmailVerified: true },
        });
      }
      const created = await tx.user.create({
        data: { email, googleSubject: payload.sub, googleEmailVerified: true, status: UserStatus.ACTIVE },
      });
      await tx.userProfile.create({
        data: { userId: created.id, fullName: payload.name?.trim() || email.split('@')[0] },
      });
      await tx.userPreference.create({ data: { userId: created.id } });
      await tx.reminderPreference.createMany({
        data: Object.values(ReminderType).map((type) => ({ userId: created.id, type, enabled: true })),
      });
      return created;
    });
    const deviceId = await this.ensureDevice(user.id, dto.deviceName, dto.platform);
    return this.buildAuthResponse(user, deviceId);
  }

  async refresh(dto: RefreshDto) {
    const tokenHash = this.hashRefreshToken(dto.refreshToken);
    const existing = await this.prisma.refreshToken.findUnique({
      where: { tokenHash },
      include: { user: true },
    });
    if (!existing || existing.revokedAt || existing.expiresAt <= new Date() || existing.user.status !== UserStatus.ACTIVE) {
      throw Errors.unauthorized('Refresh token is invalid or expired');
    }
    const rotated = await this.prisma.$transaction(async (tx) => {
      const updated = await tx.refreshToken.updateMany({
        where: { id: existing.id, revokedAt: null },
        data: { revokedAt: new Date(), lastUsedAt: new Date() },
      });
      if (updated.count !== 1) throw Errors.unauthorized('Refresh token was already used');
      return this.issueTokens(existing.user, existing.deviceId, tx);
    });
    return { ...rotated, user: await this.publicUser(existing.user.id) };
  }

  async logout(userId: string, dto: LogoutDto) {
    if (!dto.refreshToken) return { success: true, revokedCount: 0 };
    const tokenHash = this.hashRefreshToken(dto.refreshToken);
    const result = await this.prisma.refreshToken.updateMany({
      where: { userId, tokenHash, revokedAt: null },
      data: { revokedAt: new Date() },
    });
    return { success: true, revokedCount: result.count };
  }

  async logoutAll(userId: string) {
    const result = await this.prisma.refreshToken.updateMany({
      where: { userId, revokedAt: null },
      data: { revokedAt: new Date() },
    });
    return { success: true, revokedCount: result.count };
  }

  private async ensureDevice(userId: string, deviceName?: string, platform?: string): Promise<string | null> {
    if (!deviceName) return null;
    const normalizedName = deviceName.trim();
    const existing = await this.prisma.device.findFirst({
      where: { userId, deviceName: normalizedName },
    });
    if (existing) {
      await this.prisma.device.update({
        where: { id: existing.id },
        data: { lastSeenAt: new Date(), platform: platform ?? existing.platform },
      });
      return existing.id;
    }
    const created = await this.prisma.device.create({
      data: { userId, deviceName: normalizedName, platform: platform ?? 'ANDROID', lastSeenAt: new Date() },
    });
    return created.id;
  }

  private async buildAuthResponse(user: User, deviceId: string | null) {
    const tokens = await this.issueTokens(user, deviceId);
    return { ...tokens, user: await this.publicUser(user.id) };
  }

  private async issueTokens(user: User, deviceId: string | null, tx?: Prisma.TransactionClient) {
    const db = tx ?? this.prisma;
    const accessSecret = this.config.get<string>('jwt.accessSecret');
    const accessTtl = this.config.get<string>('jwt.accessTtl') ?? '15m';
    const refreshTtl = this.config.get<string>('jwt.refreshTtl') ?? '30d';
    const accessToken = await this.jwt.signAsync(
      { sub: user.id, email: user.email, typ: 'access' },
      { secret: accessSecret, expiresIn: accessTtl as never },
    );
    const refreshToken = randomBytes(48).toString('base64url');
    const now = new Date();
    await db.refreshToken.create({
      data: {
        userId: user.id,
        deviceId,
        tokenHash: this.hashRefreshToken(refreshToken),
        expiresAt: addDuration(now, refreshTtl, 30 * 24 * 60 * 60 * 1000),
      },
    });
    return {
      tokenType: 'Bearer',
      accessToken,
      refreshToken,
      expiresIn: parseDurationToSeconds(accessTtl, 900),
      refreshExpiresIn: parseDurationToSeconds(refreshTtl, 30 * 24 * 60 * 60),
    };
  }

  private async publicUser(userId: string) {
    const user = await this.prisma.user.findUniqueOrThrow({
      where: { id: userId },
      include: { profile: true, preferences: true },
    });
    return {
      id: user.id,
      email: user.email,
      phoneNumber: user.phoneNumber,
      googleEmailVerified: user.googleEmailVerified,
      status: user.status,
      isAdmin: isAdminEmail(this.config, user.email),
      profile: user.profile
        ? {
            fullName: user.profile.fullName,
            avatarStorageKey: user.profile.avatarStorageKey,
            onboardingCompletedAt: user.profile.onboardingCompletedAt,
            residenceLocation: user.profile.residenceLocation,
            dailyNeedsNotes: user.profile.dailyNeedsNotes,
            spendingHabitsNotes: user.profile.spendingHabitsNotes,
            financialPreferences: user.profile.financialPreferences,
          }
        : null,
      preferences: user.preferences,
      createdAt: user.createdAt,
      updatedAt: user.updatedAt,
    };
  }

  private hashRefreshToken(token: string): string {
    const pepper = this.config.get<string>('jwt.refreshPepper') ?? '';
    return createHash('sha256').update(`${pepper}:${token}`).digest('hex');
  }
}
