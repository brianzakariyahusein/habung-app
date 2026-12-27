import { HttpStatus, Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  IngestionSource,
  IntegrationProvider,
  IntegrationStatus,
  IntegrationType,
  Prisma,
  ReminderType,
} from '@prisma/client';
import { Credentials, OAuth2Client } from 'google-auth-library';
import { createHash, randomBytes } from 'node:crypto';
import { ApiError, Errors } from '../../common/errors';
import { decryptText, encryptBuffer } from '../../common/utils/crypto';
import { newId } from '../../common/utils/id';
import { PrismaService } from '../../prisma/prisma.service';
import { IngestionService } from '../ingestion/ingestion.service';

const GMAIL_SCOPES = ['https://www.googleapis.com/auth/gmail.readonly'];

@Injectable()
export class IntegrationsService {
  private readonly logger = new Logger(IntegrationsService.name);

  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
    private readonly ingestion: IngestionService,
  ) {}

  async startGmailConnect(userId: string) {
    const clientId = this.config.get<string>('google.oauthClientId');
    const clientSecret = this.config.get<string>('google.oauthClientSecret');
    const redirectUri = this.config.get<string>('google.gmailRedirectUri');
    if (!clientId || !clientSecret || !redirectUri) {
      throw new ApiError(
        'GOOGLE_OAUTH_NOT_CONFIGURED',
        HttpStatus.SERVICE_UNAVAILABLE,
        'Gmail OAuth is not configured on the server',
      );
    }
    const state = randomBytes(32).toString('hex');
    const codeVerifier = randomBytes(32).toString('base64url');
    const codeChallenge = createHash('sha256').update(codeVerifier).digest('base64url');
    const expiresAt = new Date(Date.now() + 10 * 60_000);
    await this.prisma.oAuthState.create({
      data: {
        id: newId(),
        userId,
        provider: IntegrationProvider.GMAIL,
        stateHash: sha256(state),
        encryptedCodeVerifier: this.encrypt(codeVerifier),
        redirectUri,
        expiresAt,
      },
    });
    const params = new URLSearchParams({
      client_id: clientId,
      redirect_uri: redirectUri,
      response_type: 'code',
      scope: GMAIL_SCOPES.join(' '),
      access_type: 'offline',
      prompt: 'consent',
      state,
      code_challenge: codeChallenge,
      code_challenge_method: 'S256',
    });
    return {
      provider: IntegrationProvider.GMAIL,
      authorizationUrl: `https://accounts.google.com/o/oauth2/v2/auth?${params.toString()}`,
      state,
      expiresAt,
      scopes: GMAIL_SCOPES,
      note: 'Buka URL persetujuan di browser. Token disimpan terenkripsi di server dan tidak pernah dikirim ke perangkat.',
    };
  }

  async handleGmailCallback(code: string | undefined, state: string | undefined) {
    if (!code || !state) {
      throw new ApiError('OAUTH_STATE_INVALID', HttpStatus.BAD_REQUEST, 'Missing OAuth code or state');
    }
    const oauthState = await this.prisma.oAuthState.findUnique({
      where: { stateHash: sha256(state) },
    });
    if (
      !oauthState ||
      oauthState.consumedAt !== null ||
      oauthState.provider !== IntegrationProvider.GMAIL ||
      oauthState.expiresAt <= new Date()
    ) {
      throw new ApiError('OAUTH_STATE_INVALID', HttpStatus.BAD_REQUEST, 'OAuth state is invalid or expired');
    }
    const verifierBytes = oauthState.encryptedCodeVerifier;
    const codeVerifier = verifierBytes
      ? decryptText(verifierBytes, this.encryptionSecret())
      : undefined;
    const client = this.oauthClient(oauthState.redirectUri);
    let tokens: Credentials;
    try {
      const response = await client.getToken({ code: code!, codeVerifier, redirect_uri: oauthState.redirectUri });
      tokens = response.tokens;
    } catch (error) {
      this.logger.warn(`Gmail OAuth token exchange failed: ${error instanceof Error ? error.message : 'unknown'}`);
      throw new ApiError('OAUTH_EXCHANGE_FAILED', HttpStatus.BAD_REQUEST, 'Unable to exchange OAuth code');
    }
    if (!tokens.access_token) {
      throw new ApiError('OAUTH_EXCHANGE_FAILED', HttpStatus.BAD_REQUEST, 'Google did not return an access token');
    }
    const email = this.emailFromIdToken(tokens.id_token) ?? 'me';
    const scopes = tokens.scope ? tokens.scope.split(/\s+/).filter(Boolean) : GMAIL_SCOPES;
    const encryptedAccess = this.encrypt(tokens.access_token);
    const encryptedRefresh = tokens.refresh_token ? this.encrypt(tokens.refresh_token) : null;
    const expiresAt = tokens.expiry_date ? new Date(tokens.expiry_date) : null;

    await this.prisma.$transaction(async (tx) => {
      await tx.oAuthState.update({
        where: { id: oauthState.id },
        data: { consumedAt: new Date() },
      });
      const existing = await tx.integrationSource.findUnique({
        where: {
          userId_provider_externalAccountRef: {
            userId: oauthState.userId,
            provider: IntegrationProvider.GMAIL,
            externalAccountRef: email,
          },
        },
      });
      if (existing) {
        await tx.integrationSource.update({
          where: { id: existing.id },
          data: {
            encryptedAccessToken: encryptedAccess,
            ...(encryptedRefresh ? { encryptedRefreshToken: encryptedRefresh } : {}),
            tokenExpiresAt: expiresAt,
            scopes,
            status: IntegrationStatus.CONNECTED,
            integrationType: IntegrationType.EMAIL,
          },
        });
      } else {
        if (!encryptedRefresh) {
          throw new ApiError(
            'OAUTH_REFRESH_TOKEN_MISSING',
            HttpStatus.BAD_REQUEST,
            'Google did not return a refresh token; revoke access and try again',
          );
        }
        await tx.integrationSource.create({
          data: {
            userId: oauthState.userId,
            provider: IntegrationProvider.GMAIL,
            integrationType: IntegrationType.EMAIL,
            externalAccountRef: email,
            encryptedRefreshToken: encryptedRefresh,
            encryptedAccessToken: encryptedAccess,
            tokenExpiresAt: expiresAt,
            scopes,
            status: IntegrationStatus.CONNECTED,
          },
        });
      }
      await tx.reminderPreference.upsert({
        where: { userId_type: { userId: oauthState.userId, type: ReminderType.NEW_TRANSACTION } },
        create: { userId: oauthState.userId, type: ReminderType.NEW_TRANSACTION, enabled: true },
        update: {},
      });
    });
    return {
      connected: true,
      provider: IntegrationProvider.GMAIL,
      email,
      status: IntegrationStatus.CONNECTED,
      scopes,
      note: 'OAuth selesai. Token tersimpan terenkripsi di server.',
    };
  }

  async list(userId: string) {
    const integrations = await this.prisma.integrationSource.findMany({
      where: { userId },
      orderBy: { createdAt: 'asc' },
    });
    return {
      data: integrations.map((integration) => ({
        id: integration.id,
        provider: integration.provider,
        integrationType: integration.integrationType,
        externalAccountRef: integration.externalAccountRef,
        scopes: integration.scopes,
        status: integration.status,
        lastSyncAt: integration.lastSyncAt,
        lastHistoryId: integration.lastHistoryId,
        createdAt: integration.createdAt,
        updatedAt: integration.updatedAt,
      })),
    };
  }

  async syncGmail(userId: string) {
    const integration = await this.prisma.integrationSource.findFirst({
      where: { userId, provider: IntegrationProvider.GMAIL },
      orderBy: { createdAt: 'desc' },
    });
    if (!integration) throw Errors.notFound('Gmail integration not found');
    if (integration.status === IntegrationStatus.DISCONNECTED) {
      throw Errors.conflict('Gmail integration is disconnected', 'INTEGRATION_DISCONNECTED');
    }
    const refreshToken = decryptText(integration.encryptedRefreshToken, this.encryptionSecret());
    const client = this.oauthClient(this.config.get<string>('google.gmailRedirectUri') ?? '');
    client.setCredentials({ refresh_token: refreshToken });
    let accessToken: string;
    try {
      const tokenResponse = await client.getAccessToken();
      if (!tokenResponse.token) throw new Error('empty access token');
      accessToken = tokenResponse.token;
    } catch (error) {
      await this.prisma.integrationSource.update({
        where: { id: integration.id },
        data: { status: IntegrationStatus.ERROR },
      });
      throw new ApiError(
        'GMAIL_AUTH_FAILED',
        HttpStatus.BAD_GATEWAY,
        `Unable to refresh Gmail access token: ${error instanceof Error ? error.message : 'unknown'}`,
        { integrationId: integration.id },
      );
    }

    const domains = ['bca.co.id', 'gopay.com', 'bankmandiri.co.id', 'bri.co.id', 'bni.co.id', 'dana.id', 'ovo.id'];
    const query = encodeURIComponent(`from:(${domains.join(' OR ')}) newer_than:7d`);
    let messageIds: string[] = [];
    try {
      const listResponse = await fetch(
        `https://gmail.googleapis.com/gmail/v1/users/me/messages?maxResults=20&q=${query}`,
        { headers: { Authorization: `Bearer ${accessToken}` } },
      );
      if (!listResponse.ok) throw new Error(`Gmail list failed with ${listResponse.status}`);
      const listJson = (await listResponse.json()) as { messages?: Array<{ id: string }> };
      messageIds = (listJson.messages ?? []).map((message) => message.id);
    } catch (error) {
      await this.prisma.integrationSource.update({
        where: { id: integration.id },
        data: { status: IntegrationStatus.ERROR },
      });
      throw new ApiError(
        'GMAIL_SYNC_FAILED',
        HttpStatus.BAD_GATEWAY,
        `Gmail sync failed: ${error instanceof Error ? error.message : 'unknown'}`,
      );
    }

    const alreadyIngestedRows = await this.prisma.ingestionEvent.findMany({
      where: {
        userId,
        source: IngestionSource.EMAIL,
        sourceKey: { in: messageIds.map((id) => `gmail:${id}`) },
      },
      select: { sourceKey: true },
    });
    const alreadyIngested = new Set(alreadyIngestedRows.map((event) => event.sourceKey));

    let ingested = 0;
    let mergedOrDuplicate = 0;
    let rejected = 0;
    for (const messageId of messageIds) {
      if (alreadyIngested.has(`gmail:${messageId}`)) continue;
      try {
        const detailResponse = await fetch(
          `https://gmail.googleapis.com/gmail/v1/users/me/messages/${messageId}?format=full`,
          { headers: { Authorization: `Bearer ${accessToken}` } },
        );
        if (!detailResponse.ok) continue;
        const detail = (await detailResponse.json()) as {
          id: string;
          snippet?: string;
          internalDate?: string;
          payload?: {
            headers?: Array<{ name: string; value: string }>;
            body?: { data?: string };
            parts?: Array<{ mimeType?: string; body?: { data?: string } }>;
          };
        };
        const headers = new Map(
          (detail.payload?.headers ?? []).map((header) => [header.name.toLowerCase(), header.value]),
        );
        const sender = headers.get('from') ?? '';
        const emailMatch = /<([^>]+)>/.exec(sender);
        const senderEmail = (emailMatch?.[1] ?? sender).trim();
        const subject = headers.get('subject') ?? '';
        const receivedAt = detail.internalDate
          ? new Date(Number(detail.internalDate)).toISOString()
          : new Date().toISOString();
        let body = detail.snippet ?? '';
        const textPart =
          detail.payload?.parts?.find((part) => part.mimeType === 'text/plain')?.body?.data ??
          detail.payload?.body?.data;
        if (textPart) {
          body = Buffer.from(textPart.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('utf8').slice(0, 20000);
        }
        const result = await this.ingestion.ingestEmail(
          userId,
          {
            sender: senderEmail,
            subject,
            body,
            receivedAt,
            messageId: detail.id,
          },
          integration.id,
        );
        ingested += 1;
        if (result.status === 'MERGED' || result.status === 'DUPLICATE') mergedOrDuplicate += 1;
        if (result.status === 'REJECTED') rejected += 1;
      } catch (error) {
        this.logger.warn(
          `Failed to process Gmail message ${messageId}: ${error instanceof Error ? error.message : 'unknown'}`,
        );
      }
    }

    const updated = await this.prisma.integrationSource.update({
      where: { id: integration.id },
      data: {
        status: IntegrationStatus.CONNECTED,
        encryptedAccessToken: encryptBuffer(accessToken, this.encryptionSecret()),
        tokenExpiresAt: client.credentials.expiry_date
          ? new Date(client.credentials.expiry_date)
          : integration.tokenExpiresAt,
        lastSyncAt: new Date(),
      },
    });
    return {
      integrationId: updated.id,
      provider: updated.provider,
      status: updated.status,
      scannedMessages: messageIds.length,
      ingested,
      mergedOrDuplicate,
      rejected,
      lastSyncAt: updated.lastSyncAt,
    };
  }

  /**
   * Background worker entrypoint: syncs every connected (or temporarily failed)
   * Gmail integration so new bank/e-wallet emails are ingested even when the
   * phone never sends a trigger (phone offline, app killed, or notifications off).
   */
  async syncAllConnectedGmail() {
    const integrations = await this.prisma.integrationSource.findMany({
      where: {
        provider: IntegrationProvider.GMAIL,
        status: { in: [IntegrationStatus.CONNECTED, IntegrationStatus.ERROR] },
      },
      select: { userId: true },
      distinct: ['userId'],
    });
    const results: Array<{ userId: string; ok: boolean; ingested?: number; error?: string }> = [];
    for (const { userId } of integrations) {
      try {
        const summary = await this.syncGmail(userId);
        results.push({ userId, ok: true, ingested: summary.ingested });
      } catch (error) {
        const message = error instanceof Error ? error.message : 'unknown';
        this.logger.warn(`Scheduled Gmail sync failed for user ${userId}: ${message}`);
        results.push({ userId, ok: false, error: message });
      }
    }
    return results;
  }

  async disconnectGmail(userId: string) {
    const integrations = await this.prisma.integrationSource.findMany({
      where: { userId, provider: IntegrationProvider.GMAIL },
    });
    for (const integration of integrations) {
      try {
        const refreshToken = decryptText(integration.encryptedRefreshToken, this.encryptionSecret());
        await fetch('https://oauth2.googleapis.com/revoke', {
          method: 'POST',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
          body: new URLSearchParams({ token: refreshToken }).toString(),
        });
      } catch (error) {
        this.logger.warn(`Google token revocation failed: ${error instanceof Error ? error.message : 'unknown'}`);
      }
    }
    const result = await this.prisma.integrationSource.deleteMany({
      where: { userId, provider: IntegrationProvider.GMAIL },
    });
    return { success: true, disconnectedCount: result.count, tokensDeleted: true };
  }

  private encrypt(value: string): Uint8Array<ArrayBuffer> {
    return encryptBuffer(value, this.encryptionSecret());
  }

  private encryptionSecret(): string {
    return this.config.get<string>('google.tokenEncryptionKey') || 'dev-only-token-key';
  }

  private oauthClient(redirectUri: string): OAuth2Client {
    return new OAuth2Client(
      this.config.get<string>('google.oauthClientId'),
      this.config.get<string>('google.oauthClientSecret'),
      redirectUri,
    );
  }

  private emailFromIdToken(idToken: string | null | undefined): string | null {
    if (!idToken) return null;
    try {
      const payload = JSON.parse(
        Buffer.from(idToken.split('.')[1] ?? '', 'base64url').toString('utf8'),
      ) as { email?: string };
      return payload.email ?? null;
    } catch {
      return null;
    }
  }
}

function sha256(value: string): string {
  return createHash('sha256').update(value).digest('hex');
}

// Keep Prisma import used for future json typing.
void Prisma;
