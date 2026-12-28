import { HttpStatus, Injectable } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import {
  OcrStatus,
  Prisma,
  TransactionAuditAction,
  TransactionStatus,
} from '@prisma/client';
import { extname } from 'node:path';
import { ApiError, Errors } from '../../common/errors';
import { newId } from '../../common/utils/id';
import { PrismaService } from '../../prisma/prisma.service';
import { StorageService } from '../../storage/storage.service';
import { LedgerService } from '../ledger/ledger.service';
import { extractReceipt } from './receipt-parser';

export interface UploadedFileLike {
  originalname: string;
  mimetype: string;
  size: number;
  buffer: Buffer;
}

const ALLOWED_MIME = new Set(['image/jpeg', 'image/png', 'image/webp', 'application/pdf']);
const FALLBACK_MAX_SIZE_BYTES = 4 * 1024 * 1024;

@Injectable()
export class AttachmentsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly storage: StorageService,
    private readonly ledger: LedgerService,
    private readonly config: ConfigService,
  ) {}

  async upload(userId: string, file: UploadedFileLike | undefined, transactionId?: string) {
    if (!file) throw Errors.validation('file is required (multipart field named "file")');
    if (!ALLOWED_MIME.has(file.mimetype)) {
      throw Errors.validation('Unsupported file type; allowed: image/jpeg, image/png, image/webp, application/pdf');
    }
    const maxBytes = this.config.get<number>('uploads.maxBytes') ?? FALLBACK_MAX_SIZE_BYTES;
    if (file.size > maxBytes) {
      const limitMb = Math.max(1, Math.round(maxBytes / (1024 * 1024)));
      throw new ApiError(
        'PAYLOAD_TOO_LARGE',
        HttpStatus.PAYLOAD_TOO_LARGE,
        `Attachment exceeds the ${limitMb} MB upload limit`,
      );
    }
    if (transactionId) await this.assertOwnedTransaction(userId, transactionId);
    if (!this.storage.isConfigured()) {
      throw new ApiError('STORAGE_UNAVAILABLE', HttpStatus.SERVICE_UNAVAILABLE, 'Object storage is not configured');
    }
    const id = newId();
    const extension = extname(file.originalname).toLowerCase().slice(0, 10) || this.extensionFor(file.mimetype);
    const storageKey = `users/${userId}/attachments/${id}${extension}`;
    await this.storage.putObject(storageKey, file.buffer, file.mimetype);
    const attachment = await this.prisma.receiptAttachment.create({
      data: {
        id,
        userId,
        transactionId: transactionId ?? null,
        storageKey,
        mimeType: file.mimetype,
        fileSizeBytes: file.size,
        ocrStatus: OcrStatus.NOT_STARTED,
      },
    });
    if (transactionId) {
      await this.ledger.writeTransactionAudit(
        this.prisma as unknown as Prisma.TransactionClient,
        userId,
        transactionId,
        TransactionAuditAction.ATTACHMENT_LINKED,
        null,
        { attachmentId: attachment.id },
      );
    }
    return this.present(attachment, null);
  }

  async get(userId: string, id: string) {
    const attachment = await this.prisma.receiptAttachment.findFirst({
      where: { id, userId, deletedAt: null },
    });
    if (!attachment) throw Errors.notFound('Attachment not found');
    const ttl = this.config.get<number>('exports.urlTtlSeconds') ?? 900;
    const url = this.storage.isConfigured()
      ? await this.storage.getDownloadUrl(attachment.storageKey, ttl)
      : null;
    return this.present(attachment, url, ttl);
  }

  async remove(userId: string, id: string) {
    const attachment = await this.prisma.receiptAttachment.findFirst({
      where: { id, userId, deletedAt: null },
    });
    if (!attachment) throw Errors.notFound('Attachment not found');
    await this.storage.deleteObject(attachment.storageKey).catch(() => undefined);
    await this.prisma.receiptAttachment.update({
      where: { id },
      data: { deletedAt: new Date() },
    });
    return { success: true, id };
  }

  async linkToTransaction(userId: string, transactionId: string, attachmentId: string) {
    const transaction = await this.assertOwnedTransaction(userId, transactionId);
    const attachment = await this.prisma.receiptAttachment.findFirst({
      where: { id: attachmentId, userId, deletedAt: null },
    });
    if (!attachment) throw Errors.notFound('Attachment not found');
    if (attachment.transactionId && attachment.transactionId !== transactionId) {
      throw Errors.conflict('Attachment is already linked to another transaction', 'ATTACHMENT_ALREADY_LINKED');
    }
    if (attachment.transactionId === transactionId) return this.present(attachment, null);
    const updated = await this.prisma.receiptAttachment.update({
      where: { id: attachmentId },
      data: { transactionId },
    });
    await this.ledger.writeTransactionAudit(
      this.prisma as unknown as Prisma.TransactionClient,
      userId,
      transaction.id,
      TransactionAuditAction.ATTACHMENT_LINKED,
      null,
      { attachmentId },
    );
    return this.present(updated, null);
  }

  async extractReceipt(userId: string, ocrText: string, attachmentId?: string) {
    const extraction = extractReceipt(ocrText);
    if (attachmentId) {
      const attachment = await this.prisma.receiptAttachment.findFirst({
        where: { id: attachmentId, userId, deletedAt: null },
      });
      if (!attachment) throw Errors.notFound('Attachment not found');
      await this.prisma.receiptAttachment.update({
        where: { id: attachmentId },
        data: {
          ocrText,
          ocrResult: extraction as unknown as Prisma.InputJsonValue,
          ocrStatus: extraction.needsManualEntry ? OcrStatus.FAILED : OcrStatus.PARSED,
        },
      });
    }
    // A receipt NEVER auto-posts; the client must confirm/edit before creating
    // a transaction source = RECEIPT.
    return {
      draft: {
        merchant: extraction.merchant,
        totalMinor: extraction.totalMinor,
        amountMinor: extraction.totalMinor,
        occurredAt: extraction.occurredAt,
        categoryHint: extraction.categoryHint,
        lineItems: extraction.lineItems,
        rawText: extraction.rawText,
        attachmentId: attachmentId ?? null,
      },
      confidence: extraction.confidence,
      aggregateConfidence: extraction.aggregateConfidence,
      needsManualEntry: extraction.needsManualEntry,
      requiresConfirmation: true,
      autoPosted: false,
    };
  }

  private async assertOwnedTransaction(userId: string, transactionId: string) {
    const transaction = await this.prisma.transaction.findFirst({
      where: { id: transactionId, userId },
    });
    if (!transaction) throw Errors.notFound('Transaction not found');
    if (transaction.status === TransactionStatus.VOIDED) {
      throw Errors.conflict('Cannot link an attachment to a voided transaction', 'TRANSACTION_VOIDED');
    }
    return transaction;
  }

  private present(
    attachment: {
      id: string;
      transactionId: string | null;
      storageKey: string;
      mimeType: string;
      fileSizeBytes: number;
      ocrStatus: OcrStatus;
      ocrText: string | null;
      ocrResult: Prisma.JsonValue | null;
      createdAt: Date;
    },
    signedUrl: string | null,
    ttlSeconds?: number,
  ) {
    return {
      id: attachment.id,
      transactionId: attachment.transactionId,
      mimeType: attachment.mimeType,
      fileSizeBytes: attachment.fileSizeBytes,
      ocrStatus: attachment.ocrStatus,
      ocrText: attachment.ocrText,
      ocrResult: attachment.ocrResult,
      createdAt: attachment.createdAt,
      ...(signedUrl
        ? { url: signedUrl, urlExpiresAt: new Date(Date.now() + (ttlSeconds ?? 900) * 1000) }
        : {}),
    };
  }

  private extensionFor(mimeType: string): string {
    switch (mimeType) {
      case 'image/jpeg':
        return '.jpg';
      case 'image/png':
        return '.png';
      case 'image/webp':
        return '.webp';
      case 'application/pdf':
        return '.pdf';
      default:
        return '.bin';
    }
  }
}
