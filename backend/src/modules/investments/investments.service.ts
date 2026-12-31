import { HttpStatus, Injectable } from '@nestjs/common';
import {
  AssetType,
  InstrumentStatus,
  InvestmentSide,
  InvestmentTransactionStatus,
  MarketFreshness,
  Prisma,
} from '@prisma/client';
import { ConfigService } from '@nestjs/config';
import { ApiError, Errors } from '../../common/errors';
import { PrismaService } from '../../prisma/prisma.service';
import {
  CreateInvestmentTransactionDto,
  ListInstrumentsDto,
  ListInvestmentTransactionsDto,
} from './dto/investments.dto';

type InstrumentWithQuote = Prisma.InvestmentInstrumentGetPayload<{ include: { quote: true } }>;

export interface PositionSummary {
  instrumentId: string;
  symbol: string;
  name: string;
  assetType: AssetType;
  quantity: number;
  averageCostMinor: number;
  costBasisMinor: number;
  currentPrice: number | null;
  marketValueMinor: number;
  unrealizedPnlMinor: number;
  unrealizedPnlPercent: number | null;
  realizedPnlMinor: number;
  freshness: MarketFreshness | null;
  quotedAt: Date | null;
}

@Injectable()
export class InvestmentsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
  ) {}

  async listInstruments(userId: string, query: ListInstrumentsDto) {
    const instruments = await this.prisma.investmentInstrument.findMany({
      where: {
        status: InstrumentStatus.ACTIVE,
        ...(query.assetType ? { assetType: query.assetType } : {}),
        ...(query.search
          ? {
              OR: [
                { symbol: { contains: query.search, mode: 'insensitive' } },
                { name: { contains: query.search, mode: 'insensitive' } },
              ],
            }
          : {}),
      },
      include: { quote: true },
      orderBy: [{ assetType: 'asc' }, { symbol: 'asc' }],
    });
    const positions = await this.positionsByInstrument(userId, instruments);
    return {
      data: instruments.map((instrument) => this.presentInstrument(instrument, positions.get(instrument.id))),
    };
  }

  async getInstrument(userId: string, id: string) {
    const instrument = await this.prisma.investmentInstrument.findFirst({
      where: { id, status: InstrumentStatus.ACTIVE },
      include: { quote: true },
    });
    if (!instrument) throw Errors.notFound('Instrument not found');
    const position = (await this.positionsByInstrument(userId, [instrument])).get(instrument.id);
    return {
      ...this.presentInstrument(instrument, position),
      position:
        position && position.quantity > 0
          ? {
              quantity: position.quantity,
              averageCostMinor: position.averageCostMinor,
              costBasisMinor: position.costBasisMinor,
              marketValueMinor: position.marketValueMinor,
              unrealizedPnlMinor: position.unrealizedPnlMinor,
              unrealizedPnlPercent: position.unrealizedPnlPercent,
              realizedPnlMinor: position.realizedPnlMinor,
            }
          : null,
      userPosition: position && position.quantity > 0 ? position : null,
      adviceDisclaimer: 'Data pasar bersifat informasional dan bukan rekomendasi investasi.',
    };
  }

  async getInstrumentHistory(id: string, period = '1M') {
    const instrument = await this.prisma.investmentInstrument.findFirst({
      where: { id, status: InstrumentStatus.ACTIVE },
      include: { quote: true },
    });
    if (!instrument) throw Errors.notFound('Instrument not found');
    const now = Date.now();
    const cutoffs: Record<string, number | null> = {
      '1H': now - 3_600_000,
      '1M': now - 30 * 86_400_000,
      '3M': now - 90 * 86_400_000,
      '1T': now - 365 * 86_400_000,
      ALL: null,
    };
    const selected = period in cutoffs ? period : '1M';
    const cutoff = cutoffs[selected];
    const points = await this.prisma.marketPriceHistory.findMany({
      where: {
        instrumentId: id,
        ...(cutoff ? { quotedAt: { gte: new Date(cutoff) } } : {}),
      },
      orderBy: { quotedAt: 'asc' },
      take: 1000,
    });
    const mapped = points.map((point) => ({
      price: Number(point.price),
      quotedAt: point.quotedAt,
      interval: point.interval,
      source: point.source,
    }));
    return {
      instrumentId: instrument.id,
      symbol: instrument.symbol,
      period: selected,
      available: mapped.length > 0,
      points: mapped,
      freshness: this.freshnessFor(instrument.quote?.quotedAt ?? null, instrument.assetType),
      quotedAt: instrument.quote?.quotedAt ?? null,
      message: mapped.length > 0 ? undefined : 'Riwayat harga belum tersedia.',
    };
  }

  async getQuotes(options: { instrumentIds?: string; symbols?: string }) {
    const ids = options.instrumentIds?.split(',').map((value) => value.trim()).filter(Boolean) ?? [];
    const symbols = options.symbols?.split(',').map((value) => value.trim()).filter(Boolean) ?? [];
    const instruments = await this.prisma.investmentInstrument.findMany({
      where: {
        status: InstrumentStatus.ACTIVE,
        ...(ids.length || symbols.length
          ? { OR: [...(ids.length ? [{ id: { in: ids } }] : []), ...(symbols.length ? [{ symbol: { in: symbols } }] : [])] }
          : {}),
      },
      include: { quote: true },
      orderBy: { symbol: 'asc' },
    });
    return {
      data: instruments.map((instrument) => ({
        instrumentId: instrument.id,
        symbol: instrument.symbol,
        name: instrument.name,
        assetType: instrument.assetType,
        currency: instrument.currency,
        price: instrument.quote ? Number(instrument.quote.price) : null,
        previousClose: instrument.quote?.previousClose ? Number(instrument.quote.previousClose) : null,
        changePercent: instrument.quote?.changePercent ? Number(instrument.quote.changePercent) : null,
        quotedAt: instrument.quote?.quotedAt ?? null,
        source: instrument.quote?.source ?? null,
        freshness: this.freshnessFor(instrument.quote?.quotedAt ?? null, instrument.assetType),
      })),
    };
  }

  async listTransactions(userId: string, query: ListInvestmentTransactionsDto) {
    const limit = Math.min(Math.max(query.limit ?? 20, 1), 100);
    const rows = await this.prisma.investmentTransaction.findMany({
      where: {
        userId,
        ...(query.instrumentId ? { instrumentId: query.instrumentId } : {}),
        ...(query.side ? { side: query.side as InvestmentSide } : {}),
      },
      include: { instrument: { select: { id: true, symbol: true, name: true, assetType: true } } },
      orderBy: [{ occurredAt: 'desc' }, { createdAt: 'desc' }],
      take: limit + 1,
      ...(query.cursor ? { cursor: { id: query.cursor }, skip: 1 } : {}),
    });
    const hasMore = rows.length > limit;
    const page = hasMore ? rows.slice(0, limit) : rows;
    return {
      data: page.map((row) => this.presentTransaction(row)),
      page: { nextCursor: hasMore ? page[page.length - 1].id : null },
    };
  }

  async createTransaction(userId: string, dto: CreateInvestmentTransactionDto) {
    const instrument = await this.prisma.investmentInstrument.findFirst({
      where: { id: dto.instrumentId, status: InstrumentStatus.ACTIVE },
      include: { quote: true },
    });
    if (!instrument) throw Errors.notFound('Instrument not found');
    if (!instrument.isTradable) {
      throw new ApiError(
        'INSTRUMENT_NOT_TRADABLE',
        HttpStatus.UNPROCESSABLE_ENTITY,
        'This instrument is informational only and cannot be traded',
      );
    }
    if (!instrument.quote) {
      throw new ApiError(
        'MARKET_PRICE_UNAVAILABLE',
        HttpStatus.UNPROCESSABLE_ENTITY,
        'No market quote is available for this instrument yet',
      );
    }
    const unitPrice = new Prisma.Decimal(instrument.quote.price);
    if (unitPrice.lte(0)) {
      throw new ApiError('MARKET_PRICE_UNAVAILABLE', HttpStatus.UNPROCESSABLE_ENTITY, 'Market quote is not usable');
    }
    const occurredAt = new Date(dto.occurredAt);
    if (Number.isNaN(occurredAt.getTime())) throw Errors.validation('occurredAt is not a valid timestamp');

    let amountMinor: bigint;
    let quantity: Prisma.Decimal;

    if (dto.side === 'BUY') {
      if (!dto.amountMinor) throw Errors.validation('amountMinor is required for BUY');
      amountMinor = BigInt(dto.amountMinor);
      quantity = new Prisma.Decimal(dto.amountMinor).div(unitPrice).toDecimalPlaces(8, Prisma.Decimal.ROUND_DOWN);
    } else {
      if (!dto.amountMinor && !dto.quantity) {
        throw Errors.validation('amountMinor or quantity is required for SELL');
      }
      if (dto.quantity) {
        quantity = new Prisma.Decimal(dto.quantity).toDecimalPlaces(8, Prisma.Decimal.ROUND_DOWN);
        amountMinor = BigInt(
          new Prisma.Decimal(quantity).mul(unitPrice).toDecimalPlaces(0, Prisma.Decimal.ROUND_HALF_UP).toFixed(0),
        );
      } else {
        amountMinor = BigInt(dto.amountMinor!);
        quantity = new Prisma.Decimal(dto.amountMinor!).div(unitPrice).toDecimalPlaces(8, Prisma.Decimal.ROUND_DOWN);
      }
      if (quantity.lte(0) || amountMinor <= 0n) {
        throw Errors.validation('Sell quantity and amount must be positive');
      }
      const holdings = await this.currentHoldings(userId, instrument.id);
      if (quantity.gt(holdings)) {
        throw new ApiError(
          'INSUFFICIENT_HOLDINGS',
          HttpStatus.UNPROCESSABLE_ENTITY,
          'Sell quantity exceeds current holdings',
          { heldQuantity: holdings.toNumber(), requestedQuantity: quantity.toNumber() },
        );
      }
    }

    try {
      const created = await this.prisma.investmentTransaction.create({
        data: {
          userId,
          instrumentId: instrument.id,
          side: dto.side as InvestmentSide,
          amountMinor,
          quantity,
          unitPrice,
          occurredAt,
          note: dto.note ?? null,
          status: InvestmentTransactionStatus.POSTED,
          clientMutationId: dto.clientMutationId ?? null,
        },
        include: { instrument: { select: { id: true, symbol: true, name: true, assetType: true } } },
      });
      return this.presentTransaction(created);
    } catch (error) {
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') {
        throw Errors.conflict('Investment transaction was already recorded', 'INVESTMENT_DUPLICATE');
      }
      throw error;
    }
  }

  async voidTransaction(userId: string, id: string) {
    const existing = await this.prisma.investmentTransaction.findFirst({ where: { id, userId } });
    if (!existing) throw Errors.notFound('Investment transaction not found');
    if (existing.status === InvestmentTransactionStatus.VOIDED) {
      return { id: existing.id, status: existing.status, voided: true };
    }
    const updated = await this.prisma.investmentTransaction.update({
      where: { id },
      data: { status: InvestmentTransactionStatus.VOIDED },
      include: { instrument: { select: { id: true, symbol: true, name: true, assetType: true } } },
    });
    return { ...this.presentTransaction(updated), voided: true };
  }

  async getPortfolio(userId: string) {
    const instruments = await this.prisma.investmentInstrument.findMany({
      include: { quote: true },
    });
    const positionsMap = await this.positionsByInstrument(userId, instruments);
    const positions = [...positionsMap.values()].filter((position) => position.quantity > 0);
    const totalMarketValueMinor = positions.reduce((sum, item) => sum + item.marketValueMinor, 0);
    const totalCostBasisMinor = positions.reduce((sum, item) => sum + item.costBasisMinor, 0);
    const totalUnrealizedPnlMinor = totalMarketValueMinor - totalCostBasisMinor;
    const totalRealizedPnlMinor = positions.reduce((sum, item) => sum + item.realizedPnlMinor, 0);
    const allocationByAsset: Record<string, { valueMinor: number; percent: number }> = {};
    for (const position of positions) {
      const bucket = allocationByAsset[position.assetType] ?? { valueMinor: 0, percent: 0 };
      bucket.valueMinor += position.marketValueMinor;
      allocationByAsset[position.assetType] = bucket;
    }
    for (const bucket of Object.values(allocationByAsset)) {
      bucket.percent = totalMarketValueMinor > 0 ? round((bucket.valueMinor / totalMarketValueMinor) * 100, 2) : 0;
    }
    let dailyChangeMinor: number | null = null;
    let hasPreviousClose = false;
    let dailyChange = 0;
    for (const instrument of instruments) {
      const position = positionsMap.get(instrument.id);
      if (!position || position.quantity <= 0 || !instrument.quote?.previousClose) continue;
      hasPreviousClose = true;
      const current = Number(instrument.quote.price);
      const previous = Number(instrument.quote.previousClose);
      dailyChange += position.quantity * (current - previous);
    }
    if (hasPreviousClose) dailyChangeMinor = Math.round(dailyChange);
    return {
      currency: 'IDR',
      empty: positions.length === 0,
      totalMarketValueMinor,
      totalCostBasisMinor,
      totalUnrealizedPnlMinor,
      totalUnrealizedPnlPercent:
        totalCostBasisMinor > 0 ? round((totalUnrealizedPnlMinor / totalCostBasisMinor) * 100, 2) : null,
      totalRealizedPnlMinor,
      dailyChangeMinor,
      allocationByAsset,
      holdings: positions,
      disclaimer: 'Nilai investasi dipisahkan dari saldo akun, pemasukan, pengeluaran, arus kas, dan anggaran. Bukan rekomendasi investasi.',
      generatedAt: new Date(),
    };
  }

  async totalMarketValueMinor(userId: string): Promise<number> {
    const totals = await this.prisma.investmentTransaction.groupBy({
      by: ['instrumentId', 'side'],
      where: { userId, status: InvestmentTransactionStatus.POSTED },
      _sum: { quantity: true },
    });
    if (totals.length === 0) return 0;

    const netQuantity = new Map<string, Prisma.Decimal>();
    for (const row of totals) {
      const current = netQuantity.get(row.instrumentId) ?? new Prisma.Decimal(0);
      const quantity = row._sum.quantity ?? new Prisma.Decimal(0);
      netQuantity.set(
        row.instrumentId,
        row.side === InvestmentSide.BUY ? current.plus(quantity) : current.minus(quantity),
      );
    }

    const heldIds = [...netQuantity.entries()]
      .filter(([, quantity]) => quantity.gt(0))
      .map(([instrumentId]) => instrumentId);
    if (heldIds.length === 0) return 0;

    const instruments = await this.prisma.investmentInstrument.findMany({
      where: { id: { in: heldIds } },
      select: { id: true, quote: { select: { price: true } } },
    });

    return instruments.reduce((sum, instrument) => {
      const quantity = netQuantity.get(instrument.id);
      const price = instrument.quote?.price;
      if (!quantity || !price) return sum;
      return sum + Math.round(quantity.toNumber() * Number(price));
    }, 0);
  }

  presentTransaction(
    row: Prisma.InvestmentTransactionGetPayload<{
      include: { instrument: { select: { id: true; symbol: true; name: true; assetType: true } } };
    }>,
  ) {
    return {
      id: row.id,
      instrumentId: row.instrumentId,
      instrument: row.instrument,
      side: row.side,
      amountMinor: row.amountMinor,
      quantity: Number(row.quantity),
      unitPrice: Number(row.unitPrice),
      occurredAt: row.occurredAt,
      note: row.note,
      status: row.status,
      clientMutationId: row.clientMutationId,
      createdAt: row.createdAt,
    };
  }

  private presentInstrument(instrument: InstrumentWithQuote, position?: PositionSummary) {
    const quote = instrument.quote;
    return {
      id: instrument.id,
      symbol: instrument.symbol,
      name: instrument.name,
      assetType: instrument.assetType,
      exchange: instrument.exchange,
      currency: instrument.currency,
      unitLabel: instrument.unitLabel,
      isTradable: instrument.isTradable,
      status: instrument.status,
      price: quote ? Number(quote.price) : null,
      previousClose: quote?.previousClose ? Number(quote.previousClose) : null,
      changePercent: quote?.changePercent ? Number(quote.changePercent) : null,
      quotedAt: quote?.quotedAt ?? null,
      source: quote?.source ?? null,
      freshness: this.freshnessFor(quote?.quotedAt ?? null, instrument.assetType),
      priceAvailable: Boolean(quote),
      position: position && position.quantity > 0 ? position : null,
    };
  }

  private async currentHoldings(userId: string, instrumentId: string): Promise<Prisma.Decimal> {
    const rows = await this.prisma.investmentTransaction.findMany({
      where: { userId, instrumentId, status: InvestmentTransactionStatus.POSTED },
    });
    let quantity = new Prisma.Decimal(0);
    for (const row of rows) {
      quantity = row.side === InvestmentSide.BUY ? quantity.plus(row.quantity) : quantity.minus(row.quantity);
    }
    return quantity;
  }

  private async positionsByInstrument(
    userId: string,
    instruments: InstrumentWithQuote[],
  ): Promise<Map<string, PositionSummary>> {
    const instrumentIds = instruments.map((instrument) => instrument.id);
    const instrumentMap = new Map(instruments.map((instrument) => [instrument.id, instrument]));
    const allTransactions = instrumentIds.length
      ? await this.prisma.investmentTransaction.findMany({
          where: { userId, instrumentId: { in: instrumentIds }, status: InvestmentTransactionStatus.POSTED },
          orderBy: [{ occurredAt: 'asc' }, { createdAt: 'asc' }],
        })
      : [];
    const grouped = new Map<string, typeof allTransactions>();
    for (const transaction of allTransactions) {
      const list = grouped.get(transaction.instrumentId) ?? [];
      list.push(transaction);
      grouped.set(transaction.instrumentId, list);
    }
    const result = new Map<string, PositionSummary>();
    for (const script of grouped.entries()) {
      const [instrumentId, rows] = script;
      const instrument = instrumentMap.get(instrumentId);
      if (!instrument) continue;
      let quantity = new Prisma.Decimal(0);
      let costBasis = new Prisma.Decimal(0);
      let realizedPnl = new Prisma.Decimal(0);
      for (const row of rows) {
        if (row.side === InvestmentSide.BUY) {
          quantity = quantity.plus(row.quantity);
          costBasis = costBasis.plus(new Prisma.Decimal(row.amountMinor.toString()));
        } else {
          if (quantity.lte(0)) continue;
          const sold = Prisma.Decimal.min(row.quantity, quantity);
          const costBasisSold = costBasis.mul(sold).div(quantity);
          const proceeds = new Prisma.Decimal(row.amountMinor.toString()).mul(sold).div(row.quantity);
          realizedPnl = realizedPnl.plus(proceeds.minus(costBasisSold));
          costBasis = costBasis.minus(costBasisSold);
          quantity = quantity.minus(sold);
        }
      }
      const quantityNumber = round(quantity.toNumber(), 8);
      const costBasisMinor = Math.round(costBasis.toNumber());
      const price = instrument.quote ? Number(instrument.quote.price) : null;
      const marketValueMinor = price !== null ? Math.round(quantityNumber * price) : 0;
      const unrealized = marketValueMinor - costBasisMinor;
      result.set(instrumentId, {
        instrumentId,
        symbol: instrument.symbol,
        name: instrument.name,
        assetType: instrument.assetType,
        quantity: quantityNumber,
        averageCostMinor: quantityNumber > 0 ? Math.round(costBasisMinor / quantityNumber) : 0,
        costBasisMinor,
        currentPrice: price,
        marketValueMinor,
        unrealizedPnlMinor: quantityNumber > 0 ? unrealized : 0,
        unrealizedPnlPercent:
          quantityNumber > 0 && costBasisMinor > 0 ? round((unrealized / costBasisMinor) * 100, 2) : null,
        realizedPnlMinor: Math.round(realizedPnl.toNumber()),
        freshness: this.freshnessFor(instrument.quote?.quotedAt ?? null, instrument.assetType),
        quotedAt: instrument.quote?.quotedAt ?? null,
      });
    }
    return result;
  }

  private freshnessFor(quotedAt: Date | null, assetType: AssetType): MarketFreshness | null {
    if (!quotedAt) return null;
    const thresholdMinutes =
      assetType === AssetType.STOCK || assetType === AssetType.CRYPTO || assetType === AssetType.INDEX
        ? (this.config.get<number>('market.liveThresholdMinutes') ?? 15)
        : 24 * 60;
    const ageMinutes = (Date.now() - quotedAt.getTime()) / 60_000;
    if (ageMinutes <= thresholdMinutes) return MarketFreshness.LIVE;
    if (ageMinutes <= thresholdMinutes * 4) return MarketFreshness.DELAYED;
    return MarketFreshness.STALE;
  }
}

function round(value: number, digits: number): number {
  const factor = 10 ** digits;
  return Math.round(value * factor) / factor;
}
