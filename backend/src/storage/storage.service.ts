import { Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { HeadBucketCommand, S3Client } from '@aws-sdk/client-s3';
import { getSignedUrl } from '@aws-sdk/s3-request-presigner';
import {
  DeleteObjectCommand,
  GetObjectCommand,
  PutObjectCommand,
} from '@aws-sdk/client-s3';

@Injectable()
export class StorageService {
  private readonly logger = new Logger(StorageService.name);
  private readonly client: S3Client | null;
  private readonly bucket: string;

  constructor(private readonly config: ConfigService) {
    const endpoint = this.config.get<string>('storage.endpoint');
    this.bucket = this.config.get<string>('storage.bucket') ?? 'habung-private';
    if (!endpoint) {
      this.client = null;
      return;
    }
    this.client = new S3Client({
      endpoint,
      region: this.config.get<string>('storage.region') ?? 'us-east-1',
      forcePathStyle: this.config.get<boolean>('storage.forcePathStyle') ?? true,
      // Supabase Storage S3 rejects flexible checksum headers for some operations
      // (presigned PUT in particular); only send them when the API requires it.
      requestChecksumCalculation: 'WHEN_REQUIRED',
      responseChecksumValidation: 'WHEN_REQUIRED',
      credentials: {
        accessKeyId: this.config.get<string>('storage.accessKey') ?? '',
        secretAccessKey: this.config.get<string>('storage.secretKey') ?? '',
      },
    });
  }

  isConfigured(): boolean {
    return this.client !== null;
  }

  async checkHealth(): Promise<boolean> {
    if (!this.client) return false;
    try {
      await this.client.send(new HeadBucketCommand({ Bucket: this.bucket }));
      return true;
    } catch (error) {
      this.logger.warn(`Object storage check failed: ${error instanceof Error ? error.message : 'unknown'}`);
      return false;
    }
  }

  async getDownloadUrl(key: string, ttlSeconds: number): Promise<string | null> {
    if (!this.client) return null;
    return getSignedUrl(this.client, new GetObjectCommand({ Bucket: this.bucket, Key: key }), { expiresIn: ttlSeconds });
  }

  async getUploadUrl(key: string, contentType: string, ttlSeconds: number): Promise<string | null> {
    if (!this.client) return null;
    return getSignedUrl(
      this.client,
      new PutObjectCommand({ Bucket: this.bucket, Key: key, ContentType: contentType }),
      { expiresIn: ttlSeconds },
    );
  }

  async putObject(key: string, body: string | Buffer, contentType: string): Promise<void> {
    if (!this.client) throw new Error('Object storage is not configured');
    await this.client.send(
      new PutObjectCommand({
        Bucket: this.bucket,
        Key: key,
        Body: body,
        ContentType: contentType,
      }),
    );
  }

  async deleteObject(key: string): Promise<void> {
    if (!this.client) return;
    await this.client.send(new DeleteObjectCommand({ Bucket: this.bucket, Key: key }));
  }

  async getObjectText(key: string): Promise<string> {
    if (!this.client) throw new Error('Object storage is not configured');
    const result = await this.client.send(new GetObjectCommand({ Bucket: this.bucket, Key: key }));
    const bytes = await result.Body?.transformToByteArray();
    return bytes ? Buffer.from(bytes).toString('utf8') : '';
  }
}
