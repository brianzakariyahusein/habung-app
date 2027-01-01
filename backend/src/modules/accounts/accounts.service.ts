import { HttpStatus, Injectable } from '@nestjs/common';
import {
  Account,
  AccountBalanceAuditAction,
  AccountStatus,
  AccountType,
  Prisma,
  TransactionStatus,
} from '@prisma/client';
import { INSTITUTION_CATALOG } from '../../common/catalog';
import { ApiError, Errors } from '../../common/errors';
import {
  TRANSACTION_PUBLIC_INCLUDE,
  TransferRowLike,
  TransferSummary,
  buildTransferSummaryMap,
  presentTransactionRow,
} from '../../common/utils/transaction-presenter';
import { LedgerService } from '../ledger/ledger.service';
import { PrismaService } from '../../prisma/prisma.service';
import { CreateAccountDto, UpdateAccountBalanceDto, UpdateAccountDto } from './dto/accounts.dto';

@Injectable()
export class AccountsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly ledger: LedgerService,
  ) {}

  async list(userId: string, status?: AccountStatus, includeArchived = false) {
    const filterStatus = includeArchived ? undefined : status ?? AccountStatus.ACTIVE;
    const accounts = await this.prisma.account.findMany({
      where: { userId, ...(filterStatus ? { status: filterStatus } : {}) },
      orderBy: [{ sortOrder: 'asc' }, { createdAt: 'asc' }],
    });
    return accounts.map((account) => this.present(account, true));
  }

  async get(userId: string, id: string) {
    const account = await this.findOwned(userId, id);
    return this.present(account, false);
  }

  /** Account detail + recent posted transactions in one request. */
  async overview(userId: string, id: string, limit = 30, cursor?: string) {
    const account = await this.findOwned(userId, id);
    const take = Math.min(Math.max(limit || 30, 1), 100);
    const rows = await this.prisma.transaction.findMany({
      where: { userId, accountId: id, status: TransactionStatus.POSTED },
      include: TRANSACTION_PUBLIC_INCLUDE,
      orderBy: [{ occurredAt: 'desc' }, { id: 'desc' }],
      take: take + 1,
      ...(cursor ? { cursor: { id: cursor }, skip: 1 } : {}),
    });
    const hasMore = rows.length > take;
    const pageRows = hasMore ? rows.slice(0, take) : rows;
    const groupIds = [
      ...new Set(pageRows.map((row) => row.transferGroupId).filter((v): v is string => Boolean(v))),
    ];
    const counterpartByTx = new Map<string, { id: string; name: string; type: string | null }>();
    let summaryByTx = new Map<string, TransferSummary>();
    if (groupIds.length > 0) {
      const siblings = await this.prisma.transaction.findMany({
        where: { userId, transferGroupId: { in: groupIds }, status: { not: TransactionStatus.VOIDED } },
        include: { account: { select: { id: true, name: true, type: true } } },
      });
      for (const row of pageRows) {
        if (!row.transferGroupId) continue;
        const sibling = siblings.find(
          (candidate) =>
            candidate.transferGroupId === row.transferGroupId && candidate.id !== row.id,
        );
        if (sibling) {
          counterpartByTx.set(row.id, {
            id: sibling.account.id,
            name: sibling.account.name,
            type: sibling.account.type,
          });
        }
      }
      summaryByTx = buildTransferSummaryMap([
        ...pageRows,
        ...siblings,
      ] as unknown as TransferRowLike[]);
    }
    return {
      account: this.present(account, false),
      transactions: {
        data: pageRows.map((row) =>
          presentTransactionRow(
            row,
            row.transferGroupId ? counterpartByTx.get(row.id) ?? null : null,
            summaryByTx.get(row.id) ?? null,
          ),
        ),
        page: { nextCursor: hasMore ? pageRows[pageRows.length - 1].id : null },
      },
    };
  }

  async create(userId: string, dto: CreateAccountDto) {
    const catalogItem = dto.institutionCode
      ? INSTITUTION_CATALOG.find((item) => item.code === dto.institutionCode)
      : undefined;
    const institutionName = dto.institutionName ?? catalogItem?.name;
    const institutionLogoKey = dto.institutionLogoKey ?? catalogItem?.logoKey;
    const initialBalanceDate = dto.initialBalanceDate ? new Date(dto.initialBalanceDate) : new Date();
    const sortOrder =
      dto.sortOrder ??
      (await this.prisma.account.count({ where: { userId, status: AccountStatus.ACTIVE } }));

    const account = await this.prisma.account.create({
      data: {
        userId,
        name: dto.name.trim(),
        institutionCode: dto.institutionCode,
        institutionName,
        institutionLogoKey,
        accountNumber: dto.accountNumber,
        holderName: dto.holderName,
        type: dto.type,
        color: dto.color,
        icon: dto.icon,
        currency: (dto.currency ?? 'IDR').toUpperCase(),
        initialBalanceMinor: BigInt(dto.initialBalanceMinor),
        initialBalanceDate,
        currentBalanceMinor: BigInt(dto.initialBalanceMinor),
        status: AccountStatus.ACTIVE,
        sortOrder,
      },
    });
    return this.present(account, false);
  }

  async update(userId: string, id: string, dto: UpdateAccountDto) {
    const existing = await this.findOwned(userId, id);
    if (dto.version !== undefined && dto.version !== existing.version) {
      throw new ApiError(
        'CONFLICT',
        HttpStatus.CONFLICT,
        'Account was modified by another request',
        { current: this.present(existing, false) },
      );
    }
    const catalogItem = dto.institutionCode
      ? INSTITUTION_CATALOG.find((item) => item.code === dto.institutionCode)
      : undefined;

    if (dto.status && dto.status !== existing.status) {
      if (dto.status === AccountStatus.ARCHIVED) {
        return this.archive(userId, id);
      }
      return this.restore(userId, id);
    }

    const data: Prisma.AccountUpdateInput = {};
    const infoFields: Array<keyof UpdateAccountDto> = [
      'name',
      'institutionCode',
      'institutionName',
      'institutionLogoKey',
      'accountNumber',
      'holderName',
      'type',
      'color',
      'icon',
      'sortOrder',
    ];
    let infoChanged = false;
    for (const field of infoFields) {
      const value = dto[field];
      if (value !== undefined) {
        (data as Record<string, unknown>)[field] = typeof value === 'string' ? value.trim() : value;
        infoChanged = true;
      }
    }
    if (dto.institutionCode && dto.institutionName === undefined && catalogItem) {
      data.institutionName = catalogItem.name;
      if (dto.institutionLogoKey === undefined) data.institutionLogoKey = catalogItem.logoKey;
    }
    if (infoChanged) {
      const updated = await this.prisma.$transaction(async (tx) => {
        const account = await tx.account.update({
          where: { id },
          data: { ...data, version: { increment: 1 } },
        });
        await tx.accountBalanceAudit.create({
          data: {
            accountId: account.id,
            userId,
            action: AccountBalanceAuditAction.EDIT_ACCOUNT_INFO,
            previousInitialBalanceMinor: existing.initialBalanceMinor,
            newInitialBalanceMinor: existing.initialBalanceMinor,
            previousInitialBalanceDate: existing.initialBalanceDate,
            newInitialBalanceDate: existing.initialBalanceDate,
            previousCurrentBalanceMinor: existing.currentBalanceMinor,
            newCurrentBalanceMinor: existing.currentBalanceMinor,
          },
        });
        return account;
      });
      return this.present(updated, false);
    }
    return this.present(existing, false);
  }

  async updateBalance(userId: string, id: string, dto: UpdateAccountBalanceDto) {
    const newInitial = BigInt(dto.initialBalanceMinor);
    const newDate = new Date(dto.initialBalanceDate);
    const { account, audit } = await this.prisma.$transaction(async (tx) => {
      const existing = await this.ledger.lockAccount(tx, userId, id);
      const newCurrent = await this.ledger.computeCurrentBalance(tx, userId, id, newInitial);
      const updated = await tx.account.update({
        where: { id },
        data: {
          initialBalanceMinor: newInitial,
          initialBalanceDate: newDate,
          currentBalanceMinor: newCurrent,
          version: { increment: 1 },
        },
      });
      const createdAudit = await tx.accountBalanceAudit.create({
        data: {
          accountId: id,
          userId,
          action: AccountBalanceAuditAction.EDIT_INITIAL_BALANCE,
          previousInitialBalanceMinor: existing.initialBalanceMinor,
          newInitialBalanceMinor: newInitial,
          previousInitialBalanceDate: existing.initialBalanceDate,
          newInitialBalanceDate: newDate,
          previousCurrentBalanceMinor: existing.currentBalanceMinor,
          newCurrentBalanceMinor: newCurrent,
          reason: dto.reason,
        },
      });
      return { account: updated, audit: createdAudit };
    });
    return { account: this.present(account, false), audit };
  }

  async audits(userId: string, id: string) {
    await this.findOwned(userId, id);
    return this.prisma.accountBalanceAudit.findMany({
      where: { accountId: id, userId },
      orderBy: { createdAt: 'desc' },
    });
  }

  async archive(userId: string, id: string) {
    const existing = await this.findOwned(userId, id);
    if (existing.status === AccountStatus.ARCHIVED) return this.present(existing, false);
    const updated = await this.prisma.$transaction(async (tx) => {
      const account = await tx.account.update({
        where: { id },
        data: { status: AccountStatus.ARCHIVED, archivedAt: new Date(), version: { increment: 1 } },
      });
      await tx.accountBalanceAudit.create({
        data: {
          accountId: id,
          userId,
          action: AccountBalanceAuditAction.ARCHIVE,
          previousInitialBalanceMinor: existing.initialBalanceMinor,
          newInitialBalanceMinor: existing.initialBalanceMinor,
          previousInitialBalanceDate: existing.initialBalanceDate,
          newInitialBalanceDate: existing.initialBalanceDate,
          previousCurrentBalanceMinor: existing.currentBalanceMinor,
          newCurrentBalanceMinor: existing.currentBalanceMinor,
        },
      });
      return account;
    });
    return this.present(updated, false);
  }

  async restore(userId: string, id: string) {
    const existing = await this.findOwned(userId, id);
    if (existing.status === AccountStatus.ACTIVE) return this.present(existing, false);
    const updated = await this.prisma.$transaction(async (tx) => {
      const account = await tx.account.update({
        where: { id },
        data: { status: AccountStatus.ACTIVE, archivedAt: null, version: { increment: 1 } },
      });
      await tx.accountBalanceAudit.create({
        data: {
          accountId: id,
          userId,
          action: AccountBalanceAuditAction.RESTORE,
          previousInitialBalanceMinor: existing.initialBalanceMinor,
          newInitialBalanceMinor: existing.initialBalanceMinor,
          previousInitialBalanceDate: existing.initialBalanceDate,
          newInitialBalanceDate: existing.initialBalanceDate,
          previousCurrentBalanceMinor: existing.currentBalanceMinor,
          newCurrentBalanceMinor: existing.currentBalanceMinor,
        },
      });
      return account;
    });
    return this.present(updated, false);
  }

  async findOwned(userId: string, id: string) {
    const account = await this.prisma.account.findFirst({ where: { id, userId } });
    if (!account) throw Errors.notFound('Account not found');
    return account;
  }

  private present(account: Account, maskNumber: boolean) {
    const catalog = account.institutionCode
      ? INSTITUTION_CATALOG.find((item) => item.code === account.institutionCode)
      : undefined;
    return {
      id: account.id,
      name: account.name,
      institutionCode: account.institutionCode,
      institutionName: account.institutionName ?? catalog?.name ?? null,
      institutionLogoKey: account.institutionLogoKey ?? catalog?.logoKey ?? null,
      accountNumber:
        maskNumber && account.accountNumber ? this.maskAccountNumber(account.accountNumber) : account.accountNumber,
      holderName: account.holderName,
      type: account.type,
      color: account.color,
      icon: account.icon,
      currency: account.currency,
      initialBalanceMinor: account.initialBalanceMinor,
      initialBalanceDate: account.initialBalanceDate,
      currentBalanceMinor: account.currentBalanceMinor,
      status: account.status,
      sortOrder: account.sortOrder,
      version: account.version,
      archivedAt: account.archivedAt,
      createdAt: account.createdAt,
      updatedAt: account.updatedAt,
    };
  }

  private maskAccountNumber(value: string): string {
    const compact = value.replace(/\s+/g, '');
    if (compact.length <= 4) return '****';
    return `****${compact.slice(-4)}`;
  }
}
