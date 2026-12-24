import { Injectable } from '@nestjs/common';
import { CategoryStatus, CategoryType, Prisma, TransactionType } from '@prisma/client';
import { Errors } from '../../common/errors';
import { PrismaService } from '../../prisma/prisma.service';
import { CreateCategoryDto, UpdateCategoryDto } from './dto/categories.dto';

export interface ListCategoriesQuery {
  type?: CategoryType;
  status?: CategoryStatus;
  includeArchived?: boolean;
}

@Injectable()
export class CategoriesService {
  constructor(private readonly prisma: PrismaService) {}

  async list(userId: string, query: ListCategoriesQuery = {}) {
    const status = query.includeArchived ? undefined : query.status ?? CategoryStatus.ACTIVE;
    return this.prisma.category.findMany({
      where: {
        OR: [{ userId: null }, { userId }],
        ...(query.type ? { type: query.type } : {}),
        ...(status ? { status } : {}),
      },
      orderBy: [{ isCustom: 'asc' }, { type: 'asc' }, { name: 'asc' }],
    });
  }

  async create(userId: string, dto: CreateCategoryDto) {
    const name = dto.name.trim();
    const duplicate = await this.prisma.category.findFirst({
      where: {
        status: CategoryStatus.ACTIVE,
        type: dto.type,
        name: { equals: name, mode: 'insensitive' },
        OR: [{ userId: null }, { userId }],
      },
    });
    if (duplicate) throw Errors.conflict('An active category with this name and type already exists', 'CATEGORY_EXISTS');
    try {
      return await this.prisma.category.create({
        data: {
          userId,
          name,
          type: dto.type,
          description: dto.description,
          icon: dto.icon,
          color: dto.color,
          isCustom: true,
          status: CategoryStatus.ACTIVE,
        },
      });
    } catch (error) {
      if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') {
        throw Errors.conflict('An active category with this name and type already exists', 'CATEGORY_EXISTS');
      }
      throw error;
    }
  }

  async update(userId: string, id: string, dto: UpdateCategoryDto) {
    const category = await this.findOwnedCustom(userId, id);
    if (dto.name !== undefined) {
      const duplicate = await this.prisma.category.findFirst({
        where: {
          id: { not: category.id },
          status: CategoryStatus.ACTIVE,
          type: category.type,
          name: { equals: dto.name.trim(), mode: 'insensitive' },
          OR: [{ userId: null }, { userId }],
        },
      });
      if (duplicate) throw Errors.conflict('An active category with this name and type already exists', 'CATEGORY_EXISTS');
    }
    return this.prisma.category.update({
      where: { id },
      data: {
        ...(dto.name !== undefined ? { name: dto.name.trim() } : {}),
        ...(dto.description !== undefined ? { description: dto.description } : {}),
        ...(dto.icon !== undefined ? { icon: dto.icon } : {}),
        ...(dto.color !== undefined ? { color: dto.color } : {}),
      },
    });
  }

  async archive(userId: string, id: string) {
    await this.findOwnedCustom(userId, id);
    return this.prisma.category.update({
      where: { id },
      data: { status: CategoryStatus.ARCHIVED },
    });
  }

  async assertUsable(
    db: Prisma.TransactionClient | PrismaService,
    userId: string,
    categoryId: string,
  ) {
    const category = await db.category.findFirst({
      where: { id: categoryId, OR: [{ userId: null }, { userId }] },
    });
    if (!category) throw Errors.notFound('Category not found');
    if (category.status !== CategoryStatus.ACTIVE) {
      throw Errors.unprocessable('CATEGORY_ARCHIVED', 'Archived category cannot be assigned to new transactions');
    }
    return category;
  }

  private async findOwnedCustom(userId: string, id: string) {
    const category = await this.prisma.category.findFirst({ where: { id, OR: [{ userId: null }, { userId }] } });
    if (!category) throw Errors.notFound('Category not found');
    if (!category.isCustom || category.userId === null) {
      throw Errors.forbidden('System categories cannot be modified');
    }
    if (category.userId !== userId) throw Errors.notFound('Category not found');
    return category;
  }
}
