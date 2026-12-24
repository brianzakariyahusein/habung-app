import { PrismaClient } from '@prisma/client';

const prisma = new PrismaClient();

const systemCategories = [
  { name: 'Makan & Minum', type: 'EXPENSE' as const, icon: 'utensils', color: '#F97316', description: 'Makan, minum, dan jajan' },
  { name: 'Transportasi', type: 'EXPENSE' as const, icon: 'car', color: '#3B82F6', description: 'Transportasi dan bahan bakar' },
  { name: 'Tagihan & Utilitas', type: 'EXPENSE' as const, icon: 'receipt', color: '#8B5CF6', description: 'Listrik, air, internet, pulsa' },
  { name: 'Belanja', type: 'EXPENSE' as const, icon: 'shopping-bag', color: '#EC4899', description: 'Belanja kebutuhan dan pakaian' },
  { name: 'Hiburan', type: 'EXPENSE' as const, icon: 'film', color: '#14B8A6', description: 'Langganan dan hiburan' },
  { name: 'Kesehatan', type: 'EXPENSE' as const, icon: 'heart-pulse', color: '#EF4444', description: 'Obat dan layanan kesehatan' },
  { name: 'Pendidikan', type: 'EXPENSE' as const, icon: 'graduation-cap', color: '#6366F1', description: 'Biaya pendidikan' },
  { name: 'Rumah', type: 'EXPENSE' as const, icon: 'home', color: '#A16207', description: 'Sewa, perbaikan, dan perabot' },
  { name: 'Lainnya', type: 'EXPENSE' as const, icon: 'ellipsis', color: '#64748B', description: 'Pengeluaran lain' },
  { name: 'Gaji', type: 'INCOME' as const, icon: 'wallet', color: '#16A34A', description: 'Pemasukan gaji' },
  { name: 'Freelance', type: 'INCOME' as const, icon: 'briefcase', color: '#0EA5E9', description: 'Pemasukan freelance' },
  { name: 'Investasi', type: 'INCOME' as const, icon: 'trending-up', color: '#22C55E', description: 'Dividen/imbal hasil (dicatat terpisah dari valuasi)' },
  { name: 'Lainnya', type: 'INCOME' as const, icon: 'ellipsis', color: '#64748B', description: 'Pemasukan lain' },
];

const instruments = [
  { symbol: 'BBCA', name: 'Bank Central Asia Tbk', assetType: 'STOCK' as const, exchange: 'IDX', unitLabel: 'lembar', price: 9750 },
  { symbol: 'TLKM', name: 'Telkom Indonesia Tbk', assetType: 'STOCK' as const, exchange: 'IDX', unitLabel: 'lembar', price: 2850 },
  { symbol: 'BANKMANDIRI-RD', name: 'Reksa Dana Pasar Uang Mandiri', assetType: 'MUTUAL_FUND' as const, exchange: 'IDX', unitLabel: 'unit', price: 1250 },
  { symbol: 'SCHRODER-RD', name: 'Reksa Dana Campuran Schroder', assetType: 'MUTUAL_FUND' as const, exchange: 'IDX', unitLabel: 'unit', price: 2450 },
  { symbol: 'BTC-IDR', name: 'Bitcoin (IDR)', assetType: 'CRYPTO' as const, exchange: 'INDODAX', unitLabel: 'BTC', price: 1_500_000_000 },
  { symbol: 'ETH-IDR', name: 'Ethereum (IDR)', assetType: 'CRYPTO' as const, exchange: 'INDODAX', unitLabel: 'ETH', price: 50_000_000 },
  { symbol: 'XAU-IDR', name: 'Emas Antam (IDR)', assetType: 'GOLD' as const, exchange: 'ANTAM', unitLabel: 'gram', price: 1_300_000 },
];

async function seedMarketData(instrumentId: string, price: number) {
  const now = new Date();
  const quotedAt = new Date(now.getTime() - 2 * 60_000);
  const previousClose = Math.round(price * 0.994 * 100) / 100;
  const changePercent = Math.round(((price - previousClose) / previousClose) * 100 * 10000) / 10000;
  await prisma.marketQuote.upsert({
    where: { instrumentId },
    create: {
      instrumentId,
      price,
      previousClose,
      changePercent,
      quotedAt,
      source: 'local-seed',
      freshness: 'LIVE',
    },
    update: {
      price,
      previousClose,
      changePercent,
      quotedAt,
      source: 'local-seed',
      freshness: 'LIVE',
    },
  });
  // Deterministic 30-day daily history for local chart demonstrations.
  const history = Array.from({ length: 30 }, (_, index) => {
    const daysAgo = 29 - index;
    const day = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() - daysAgo));
    const drift = 1 + Math.sin(index / 3) * 0.025;
    const dayPrice = Math.round(price * drift * 100) / 100;
    return {
      instrumentId,
      price: dayPrice,
      quotedAt: day,
      interval: 'DAILY' as const,
      source: 'local-seed',
    };
  });
  await prisma.marketPriceHistory.createMany({ data: history, skipDuplicates: true });
}

async function main() {
  for (const category of systemCategories) {
    const existing = await prisma.category.findFirst({
      where: { userId: null, name: category.name, type: category.type, status: 'ACTIVE' },
    });
    if (!existing) {
      await prisma.category.create({ data: category });
    } else {
      await prisma.category.update({
        where: { id: existing.id },
        data: { icon: category.icon, color: category.color, description: category.description },
      });
    }
  }

  for (const instrument of instruments) {
    const { price, ...data } = instrument;
    const saved = await prisma.investmentInstrument.upsert({
      where: { symbol: data.symbol },
      create: data,
      update: { name: data.name, assetType: data.assetType, exchange: data.exchange, unitLabel: data.unitLabel, isTradable: true },
    });
    await seedMarketData(saved.id, price);
  }

  // Informational index only (TDD Section 6.15: is_tradable = false).
  const ihsg = await prisma.investmentInstrument.upsert({
    where: { symbol: 'IHSG' },
    create: { symbol: 'IHSG', name: 'Indeks Harga Saham Gabungan', assetType: 'INDEX', exchange: 'IDX', unitLabel: 'poin', isTradable: false },
    update: { isTradable: false },
  });
  await seedMarketData(ihsg.id, 7200);

  console.log(`Seed selesai: ${systemCategories.length} kategori sistem, ${instruments.length + 1} instrumen + kutipan/riwayat lokal.`);
}

main()
  .catch((error) => {
    console.error(error);
    process.exit(1);
  })
  .finally(async () => {
    await prisma.$disconnect();
  });
