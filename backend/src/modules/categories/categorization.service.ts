import { Injectable } from '@nestjs/common';
import {
  CategorizationSource,
  CategoryStatus,
  CategoryType,
  Prisma,
  TransactionType,
} from '@prisma/client';
import { PrismaService } from '../../prisma/prisma.service';

type Db = Prisma.TransactionClient | PrismaService;

export interface CategorizationResult {
  categoryId: string | null;
  source: CategorizationSource | null;
  confidence: number | null;
  uncategorized: boolean;
}

const KEYWORDS: Array<{ type: CategoryType; category: string; pattern: RegExp }> = [
  {
    type: CategoryType.EXPENSE,
    category: 'Makan & Minum',
    pattern: /\b(makan|minum|kopi|nasi|warung|resto|restaurant|food|jajan|sarapan|bakso|mie|ayam|kafe|cafe)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Transportasi',
    pattern: /\b(gojek|grab|ojek|bensin|bbm|pertalite|pertamax|transport|transportasi|krl|mrt|lrt|bus|tol|parkir|taksi|taxi)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Tagihan & Utilitas',
    pattern: /\b(listrik|pln|pdam|air|internet|wifi|pulsa|telkom|tagihan|bpjs|gas)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Belanja',
    pattern: /\b(belanja|toko|market|minimarket|indomaret|alfamart|shopee|tokopedia|lazada|beli|baju|sepatu)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Hiburan',
    pattern: /\b(nonton|bioskop|film|netflix|spotify|game|hiburan|langganan|subscription)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Kesehatan',
    pattern: /\b(obat|apotek|dokter|rumah sakit|klinik|kesehatan|vitamin)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Pendidikan',
    pattern: /\b(kursus|kuliah|sekolah|buku|pendidikan|spp|ujian)\b/i,
  },
  {
    type: CategoryType.EXPENSE,
    category: 'Rumah',
    pattern: /\b(sewa|kos|kontrakan|perbaikan|perabot|rumah|furniture)\b/i,
  },
  {
    type: CategoryType.INCOME,
    category: 'Gaji',
    pattern: /\b(gaji|salary|payroll|upah)\b/i,
  },
  {
    type: CategoryType.INCOME,
    category: 'Freelance',
    pattern: /\b(freelance|proyek|project|klien|client)\b/i,
  },
  {
    type: CategoryType.INCOME,
    category: 'Investasi',
    pattern: /\b(dividen|bunga|imbal\s*hasil|kupon|coupon)\b/i,
  },
];

@Injectable()
export class CategorizationService {
  constructor(private readonly prisma: PrismaService) {}

  async categorize(
    db: Db,
    userId: string,
    input: { description?: string | null; type: TransactionType; merchantKey?: string | null },
  ): Promise<CategorizationResult> {
    if (input.type !== TransactionType.INCOME && input.type !== TransactionType.EXPENSE) {
      return { categoryId: null, source: null, confidence: null, uncategorized: false };
    }
    const categoryType = input.type === TransactionType.INCOME ? CategoryType.INCOME : CategoryType.EXPENSE;
    const merchantKey = input.merchantKey?.trim() || undefined;
    const text = input.description?.trim() ?? '';

    if (merchantKey && merchantKey !== 'unknown') {
      const rule = await db.categoryRule.findFirst({
        where: {
          userId,
          merchantKey,
          category: { status: CategoryStatus.ACTIVE },
        },
        orderBy: [{ hitCount: 'desc' }, { confidence: 'desc' }],
      });
      if (rule) {
        return {
          categoryId: rule.categoryId,
          source: CategorizationSource.LEARNED_RULE,
          confidence: Number(rule.confidence),
          uncategorized: false,
        };
      }
    }

    for (const entry of KEYWORDS) {
      if (entry.type !== categoryType || !entry.pattern.test(text)) continue;
      const category = await db.category.findFirst({
        where: {
          userId: null,
          name: entry.category,
          type: categoryType,
          status: CategoryStatus.ACTIVE,
        },
        select: { id: true },
      });
      if (category) {
        return {
          categoryId: category.id,
          source: CategorizationSource.SYSTEM_DEFAULT,
          confidence: 0.85,
          uncategorized: false,
        };
      }
    }

    // Every income transaction should still carry a category even when no
    // keyword matches; fall back to the system "Lainnya" income category.
    if (categoryType === CategoryType.INCOME) {
      const fallback = await db.category.findFirst({
        where: {
          userId: null,
          name: 'Lainnya',
          type: CategoryType.INCOME,
          status: CategoryStatus.ACTIVE,
        },
        select: { id: true },
      });
      if (fallback) {
        return {
          categoryId: fallback.id,
          source: CategorizationSource.SYSTEM_DEFAULT,
          confidence: 0.5,
          uncategorized: false,
        };
      }
    }

    return { categoryId: null, source: null, confidence: null, uncategorized: true };
  }
}
