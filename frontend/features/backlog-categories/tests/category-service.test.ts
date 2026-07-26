import { describe, it, expect, vi, beforeEach } from 'vitest';
import { CategoryService } from '../services/category-service';
import { categoryRepository } from '../services/category-repository';
import { ValidationError } from '../../../core/errors/app-error';
import type { BacklogCategory } from '../types/category.types';

vi.mock('../services/category-repository');

describe('CategoryService', () => {
  let service: CategoryService;

  const category = (overrides: Partial<BacklogCategory> = {}): BacklogCategory => ({
    id: 'cat1',
    name: 'Critical',
    position: 0,
    boardId: 'board1',
    createdAt: '2024-01-01T00:00:00Z',
    updatedAt: '2024-01-01T00:00:00Z',
    ...overrides,
  });

  beforeEach(() => {
    service = new CategoryService();
    vi.clearAllMocks();
  });

  describe('getCategoriesByBoardId', () => {
    it('should delegate to the repository', async () => {
      const categories = [category()];
      vi.spyOn(categoryRepository, 'getByBoardId').mockResolvedValue(categories);

      const result = await service.getCategoriesByBoardId('board1');

      expect(result).toEqual(categories);
      expect(categoryRepository.getByBoardId).toHaveBeenCalledWith('board1');
    });
  });

  describe('createCategory', () => {
    it('should create a valid category', async () => {
      const created = category();
      vi.spyOn(categoryRepository, 'create').mockResolvedValue(created);

      const result = await service.createCategory({
        name: 'Critical',
        position: 0,
        boardId: 'board1',
      });

      expect(result).toEqual(created);
    });

    it('should reject an empty name', async () => {
      await expect(
        service.createCategory({ name: '   ', position: 0, boardId: 'board1' })
      ).rejects.toBeInstanceOf(ValidationError);
      expect(categoryRepository.create).not.toHaveBeenCalled();
    });

    it('should reject a name longer than 100 characters', async () => {
      await expect(
        service.createCategory({ name: 'x'.repeat(101), position: 0, boardId: 'board1' })
      ).rejects.toBeInstanceOf(ValidationError);
      expect(categoryRepository.create).not.toHaveBeenCalled();
    });

    it('should reject a negative position', async () => {
      await expect(
        service.createCategory({ name: 'Critical', position: -1, boardId: 'board1' })
      ).rejects.toBeInstanceOf(ValidationError);
      expect(categoryRepository.create).not.toHaveBeenCalled();
    });
  });

  describe('updateCategory', () => {
    it('should pass a partial update through', async () => {
      const updated = category({ position: 2 });
      vi.spyOn(categoryRepository, 'update').mockResolvedValue(updated);

      const result = await service.updateCategory('cat1', { position: 2 });

      expect(result).toEqual(updated);
      expect(categoryRepository.update).toHaveBeenCalledWith('cat1', { position: 2 });
    });

    it('should validate a name only when one is given', async () => {
      vi.spyOn(categoryRepository, 'update').mockResolvedValue(category());

      await service.updateCategory('cat1', { position: 1 });

      expect(categoryRepository.update).toHaveBeenCalled();
    });

    it('should reject an empty name', async () => {
      await expect(service.updateCategory('cat1', { name: '' })).rejects.toBeInstanceOf(
        ValidationError
      );
      expect(categoryRepository.update).not.toHaveBeenCalled();
    });

    it('should reject a negative position', async () => {
      await expect(service.updateCategory('cat1', { position: -1 })).rejects.toBeInstanceOf(
        ValidationError
      );
      expect(categoryRepository.update).not.toHaveBeenCalled();
    });
  });

  describe('deleteCategory', () => {
    it('should delegate to the repository', async () => {
      vi.spyOn(categoryRepository, 'delete').mockResolvedValue(undefined);

      await service.deleteCategory('cat1');

      expect(categoryRepository.delete).toHaveBeenCalledWith('cat1');
    });
  });

  describe('sortByPosition', () => {
    it('should order categories by ascending position', () => {
      const input = [
        category({ id: 'b', position: 2 }),
        category({ id: 'a', position: 0 }),
        category({ id: 'c', position: 1 }),
      ];

      const result = service.sortByPosition(input);

      expect(result.map(c => c.id)).toEqual(['a', 'c', 'b']);
    });

    it('should not mutate the input array', () => {
      const input = [category({ id: 'b', position: 2 }), category({ id: 'a', position: 0 })];

      service.sortByPosition(input);

      expect(input.map(c => c.id)).toEqual(['b', 'a']);
    });
  });
});
