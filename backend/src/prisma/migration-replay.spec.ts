import { randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { PrismaClient } from '@prisma/client';

const databaseUrl = process.env.DATABASE_URL;
const describeDb = databaseUrl ? describe : describe.skip;

function adminClient(): PrismaClient {
  const url = new URL(databaseUrl!);
  url.pathname = '/postgres';
  return new PrismaClient({ datasources: { db: { url: url.toString() } } });
}

describeDb('Prisma migration SQL replay on a fresh database', () => {
  const dbName = `habung_shadow_${randomUUID().replace(/-/g, '').slice(0, 12)}`;
  const shadowUrl = (() => {
    if (!databaseUrl) return '';
    const url = new URL(databaseUrl);
    url.pathname = `/${dbName}`;
    return url.toString();
  })();
  let shadow: PrismaClient | null = null;

  beforeAll(async () => {
    const admin = adminClient();
    try {
      await admin.$executeRawUnsafe(`CREATE DATABASE "${dbName}"`);
    } finally {
      await admin.$disconnect();
    }
    shadow = new PrismaClient({ datasources: { db: { url: shadowUrl } } });
    await shadow.$connect();
    const migrationSql = readFileSync(
      resolve(__dirname, '../../prisma/migrations/20261224160000_init/migration.sql'),
      'utf8',
    );
    const statements = migrationSql
      .split(';')
      .map((statement) => statement.trim())
      .filter((statement) => statement.length > 0);
    for (const statement of statements) {
      await shadow.$executeRawUnsafe(statement);
    }
  }, 60_000);

  afterAll(async () => {
    if (shadow) await shadow.$disconnect();
    const admin = adminClient();
    try {
      await admin.$executeRawUnsafe(`DROP DATABASE IF EXISTS "${dbName}" WITH (FORCE)`);
    } finally {
      await admin.$disconnect();
    }
  }, 30_000);

  it('applies every migration statement and creates all tables', async () => {
    const tables = await shadow!.$queryRaw<Array<{ table_name: string }>>`
      SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'
    `;
    const names = tables.map((row) => row.table_name);
    expect(names).toContain('transactions');
    expect(names).toContain('budgets');
    expect(names).toContain('investment_transactions');
    expect(names.length).toBeGreaterThanOrEqual(33);
  });
});
