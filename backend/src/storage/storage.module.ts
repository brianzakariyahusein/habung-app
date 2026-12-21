import { S3Client } from '@aws-sdk/client-s3';
import { Global, Module } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import type { AppConfig } from '../config/configuration.js';
import { StorageService } from './storage.service.js';

export const S3_CLIENT = Symbol('S3_CLIENT');
export const S3_BUCKET = Symbol('S3_BUCKET');

@Global()
@Module({
  providers: [
    {
      provide: S3_CLIENT,
      inject: [ConfigService],
      useFactory: (config: ConfigService<AppConfig, true>) => {
        const storage = config.get('storage', { infer: true });
        return new S3Client({
          endpoint: storage.endpoint,
          region: storage.region,
          forcePathStyle: storage.forcePathStyle,
          credentials: {
            accessKeyId: storage.accessKey,
            secretAccessKey: storage.secretKey,
          },
        });
      },
    },
    {
      provide: S3_BUCKET,
      inject: [ConfigService],
      useFactory: (config: ConfigService<AppConfig, true>) =>
        config.get('storage', { infer: true }).bucket,
    },
    {
      provide: StorageService,
      inject: [S3_CLIENT, S3_BUCKET],
      useFactory: (client: S3Client, bucket: string) =>
        new StorageService(client, bucket),
    },
  ],
  exports: [StorageService, S3_CLIENT, S3_BUCKET],
})
export class StorageModule {}
