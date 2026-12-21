import { Injectable, Logger } from '@nestjs/common';
import {
  DeleteObjectCommand,
  GetObjectCommand,
  S3Client,
} from '@aws-sdk/client-s3';
import { getSignedUrl } from '@aws-sdk/s3-request-presigner';

/**
 * Placeholder object-storage service for private receipt attachments and
 * temporary import files (TDD §2.2, §6.3.3, §9).
 *
 * TODO(M5/M6): upload multipart files, validate MIME/size, delete per retention,
 * generate short-lived signed URLs.
 */
@Injectable()
export class StorageService {
  private readonly logger = new Logger(StorageService.name);

  constructor(
    private readonly client: S3Client,
    private readonly bucket: string,
  ) {}

  /** Example helper: short-lived signed URL for a private object. */
  async getSignedDownloadUrl(key: string, expiresInSeconds = 300): Promise<string> {
    this.logger.debug(`Presigning ${key}`);
    return getSignedUrl(
      this.client,
      new GetObjectCommand({ Bucket: this.bucket, Key: key }),
      { expiresIn: expiresInSeconds },
    );
  }

  /** Example helper: delete an object (e.g. removed attachment). */
  async deleteObject(key: string): Promise<void> {
    await this.client.send(
      new DeleteObjectCommand({ Bucket: this.bucket, Key: key }),
    );
  }
}
