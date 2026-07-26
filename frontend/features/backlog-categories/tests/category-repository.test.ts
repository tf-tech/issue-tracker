import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { CategoryRepository } from '../services/category-repository';
import { ApiError } from '../../../core/errors/app-error';
import type { BacklogCategory } from '../types/category.types';

describe('CategoryRepository', () => {
  let repository: CategoryRepository;
  let fetchMock: ReturnType<typeof vi.fn>;

  const mockCategory: BacklogCategory = {
    id: 'cat1',
    name: 'Critical',
    position: 0,
    boardId: 'board1',
    createdAt: '2024-01-01T00:00:00Z',
    updatedAt: '2024-01-01T00:00:00Z',
  };

  beforeEach(() => {
    repository = new CategoryRepository();
    fetchMock = vi.fn();
    global.fetch = fetchMock as unknown as typeof fetch;
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  describe('getByBoardId', () => {
    it('should fetch the categories of a board', async () => {
      fetchMock.mockResolvedValue({
        ok: true,
        text: async () => JSON.stringify([mockCategory]),
      });

      const result = await repository.getByBoardId('board1');

      expect(result).toEqual([mockCategory]);
      expect(fetchMock).toHaveBeenCalledWith(
        '/api/boards/board1/backlog-categories',
        expect.objectContaining({
          headers: expect.objectContaining({ 'Content-Type': 'application/json' }),
        })
      );
    });

    it('should retry on network error', async () => {
      fetchMock
        .mockRejectedValueOnce(new Error('Network error'))
        .mockResolvedValue({ ok: true, text: async () => JSON.stringify([mockCategory]) });

      const promise = repository.getByBoardId('board1');
      await vi.runAllTimersAsync();

      await expect(promise).resolves.toEqual([mockCategory]);
      expect(fetchMock).toHaveBeenCalledTimes(2);
    });
  });

  describe('create', () => {
    it('should post to the board and keep boardId out of the body', async () => {
      fetchMock.mockResolvedValue({
        ok: true,
        text: async () => JSON.stringify(mockCategory),
      });

      const result = await repository.create({ name: 'Critical', position: 0, boardId: 'board1' });

      expect(result).toEqual(mockCategory);
      expect(fetchMock).toHaveBeenCalledWith(
        '/api/boards/board1/backlog-categories',
        expect.objectContaining({
          method: 'POST',
          body: JSON.stringify({ name: 'Critical', position: 0 }),
        })
      );
    });
  });

  describe('update', () => {
    it('should patch a category by its own ID', async () => {
      const updated = { ...mockCategory, position: 3 };
      fetchMock.mockResolvedValue({
        ok: true,
        text: async () => JSON.stringify(updated),
      });

      const result = await repository.update('cat1', { position: 3 });

      expect(result).toEqual(updated);
      expect(fetchMock).toHaveBeenCalledWith(
        '/api/backlog-categories/cat1',
        expect.objectContaining({
          method: 'PATCH',
          body: JSON.stringify({ position: 3 }),
        })
      );
    });
  });

  describe('delete', () => {
    it('should delete a category by its own ID', async () => {
      fetchMock.mockResolvedValue({ ok: true, text: async () => '' });

      await repository.delete('cat1');

      expect(fetchMock).toHaveBeenCalledWith(
        '/api/backlog-categories/cat1',
        expect.objectContaining({ method: 'DELETE' })
      );
    });
  });

  describe('error handling', () => {
    it('should not retry client errors', async () => {
      fetchMock.mockResolvedValue({
        ok: false,
        status: 404,
        statusText: 'Not Found',
        text: async () => 'Category not found',
      });

      const promise = repository.getByBoardId('board1');
      const settled = promise.catch(() => {
        /* asserted below */
      });
      await vi.runAllTimersAsync();

      await expect(promise).rejects.toBeInstanceOf(ApiError);
      await settled;
      expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('should wrap network failures in an ApiError', async () => {
      fetchMock.mockRejectedValue(new Error('Failed to fetch'));

      const promise = repository.getByBoardId('board1');
      const settled = promise.catch(() => {
        /* asserted below */
      });
      await vi.runAllTimersAsync();

      await expect(promise).rejects.toThrow(ApiError);
      await settled;
    });
  });
});
