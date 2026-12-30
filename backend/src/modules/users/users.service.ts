import { Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { isAdminEmail } from '../../common/admin';
import { Prisma, ReminderType, UserStatus } from '@prisma/client';
import { Errors } from '../../common/errors';
import { normalizePhoneNumber, isValidPhoneNumber } from '../../common/utils/phone';
import { v4 as uuidv4 } from 'uuid';
import { PrismaService } from '../../prisma/prisma.service';
import {
  CreateDeviceDto,
  UpdatePreferencesDto,
  UpdateProfileDto,
  UpdateReminderPreferenceDto,
} from './dto/users.dto';

@Injectable()
export class UsersService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
  ) {}

  async getMe(userId: string) {
    const user = await this.prisma.user.findUnique({
      where: { id: userId },
      include: { profile: true, preferences: true },
    });
    if (!user) throw Errors.notFound('User not found');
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

  async updateMe(userId: string, dto: UpdateProfileDto) {
    const profile = await this.prisma.userProfile.findUnique({ where: { userId } });
    if (!profile) throw Errors.notFound('Profile not found');
    const data: Prisma.UserProfileUpdateInput = {};
    if (dto.fullName !== undefined) data.fullName = dto.fullName.trim();
    if (dto.avatarStorageKey !== undefined) data.avatarStorageKey = dto.avatarStorageKey;
    if (dto.residenceLocation !== undefined) data.residenceLocation = dto.residenceLocation;
    if (dto.dailyNeedsNotes !== undefined) data.dailyNeedsNotes = dto.dailyNeedsNotes;
    if (dto.spendingHabitsNotes !== undefined) data.spendingHabitsNotes = dto.spendingHabitsNotes;
    if (dto.financialPreferences !== undefined) {
      data.financialPreferences = dto.financialPreferences as Prisma.InputJsonValue;
    }
    if (dto.onboardingCompletedAt !== undefined) data.onboardingCompletedAt = new Date(dto.onboardingCompletedAt);
    await this.prisma.userProfile.update({ where: { userId }, data });
    return this.getMe(userId);
  }

  async deleteMe(userId: string) {
    await this.prisma.$transaction([
      this.prisma.user.update({ where: { id: userId }, data: { status: UserStatus.DELETED } }),
      this.prisma.refreshToken.updateMany({
        where: { userId, revokedAt: null },
        data: { revokedAt: new Date() },
      }),
    ]);
    return { success: true };
  }

  async getPreferences(userId: string) {
    const preferences = await this.prisma.userPreference.upsert({
      where: { userId },
      update: {},
      create: { userId },
    });
    return preferences;
  }

  async updatePreferences(userId: string, dto: UpdatePreferencesDto) {
    await this.getPreferences(userId);
    const data: Prisma.UserPreferenceUpdateInput = {};
    for (const [key, value] of Object.entries(dto)) {
      if (value !== undefined) (data as Record<string, unknown>)[key] = value;
    }
    return this.prisma.userPreference.update({ where: { userId }, data });
  }

  async getReminderPreferences(userId: string) {
    const existing = await this.prisma.reminderPreference.findMany({
      where: { userId },
      orderBy: { type: 'asc' },
    });
    const byType = new Map(existing.map((item) => [item.type, item]));
    return Object.values(ReminderType).map((type) => {
      const item = byType.get(type);
      return {
        type,
        enabled: item?.enabled ?? true,
        preferredTime: item?.preferredTime ? this.formatTime(item.preferredTime) : null,
      };
    });
  }

  async updateReminderPreference(userId: string, dto: UpdateReminderPreferenceDto) {
    const existing = await this.prisma.reminderPreference.findUnique({
      where: { userId_type: { userId, type: dto.type } },
    });
    const data: Prisma.ReminderPreferenceUpdateInput = {};
    if (dto.enabled !== undefined) data.enabled = dto.enabled;
    if (dto.preferredTime !== undefined) data.preferredTime = this.parseTime(dto.preferredTime);
    const saved = existing
      ? await this.prisma.reminderPreference.update({ where: { id: existing.id }, data })
      : await this.prisma.reminderPreference.create({
          data: {
            userId,
            type: dto.type,
            enabled: dto.enabled ?? true,
            preferredTime: dto.preferredTime ? this.parseTime(dto.preferredTime) : null,
          },
        });
    return {
      type: saved.type,
      enabled: saved.enabled,
      preferredTime: saved.preferredTime ? this.formatTime(saved.preferredTime) : null,
    };
  }

  async listDevices(userId: string) {
    const now = new Date();
    const devices = await this.prisma.device.findMany({
      where: { userId },
      include: { refreshTokens: { where: { revokedAt: null, expiresAt: { gt: now } }, select: { id: true } } },
      orderBy: { lastSeenAt: 'desc' },
    });
    return devices.map((device) => ({
      id: device.id,
      deviceName: device.deviceName,
      platform: device.platform,
      fcmToken: device.fcmToken,
      lastSeenAt: device.lastSeenAt,
      activeSessions: device.refreshTokens.length,
      createdAt: device.createdAt,
    }));
  }

  async createDevice(userId: string, dto: CreateDeviceDto) {
    if (dto.fcmToken) {
      const existing = await this.prisma.device.findUnique({ where: { fcmToken: dto.fcmToken } });
      if (existing && existing.userId !== userId) throw Errors.conflict('FCM token belongs to another user', 'DEVICE_TOKEN_CONFLICT');
      if (existing) {
        return this.prisma.device.update({
          where: { id: existing.id },
          data: { deviceName: dto.deviceName, platform: dto.platform ?? existing.platform, lastSeenAt: new Date() },
        });
      }
    }
    return this.prisma.device.create({
      data: {
        userId,
        deviceName: dto.deviceName,
        platform: dto.platform ?? 'ANDROID',
        fcmToken: dto.fcmToken,
        lastSeenAt: new Date(),
      },
    });
  }

  async deleteDevice(userId: string, deviceId: string) {
    const device = await this.prisma.device.findFirst({ where: { id: deviceId, userId } });
    if (!device) throw Errors.notFound('Device not found');
    await this.prisma.$transaction([
      this.prisma.refreshToken.updateMany({
        where: { userId, deviceId, revokedAt: null },
        data: { revokedAt: new Date() },
      }),
      this.prisma.device.delete({ where: { id: deviceId } }),
    ]);
    return { success: true };
  }

  private parseTime(value: string): Date {
    const [hour, minute] = value.split(':').map((part) => Number.parseInt(part, 10));
    return new Date(Date.UTC(1970, 0, 1, hour, minute, 0));
  }

  private formatTime(value: Date): string {
    return `${String(value.getUTCHours()).padStart(2, '0')}:${String(value.getUTCMinutes()).padStart(2, '0')}`;
  }
}
