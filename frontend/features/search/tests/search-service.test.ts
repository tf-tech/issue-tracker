import { describe, it, expect, vi, beforeEach } from 'vitest';
import { SearchService } from '../services/search-service';
import { taskRepository } from '../../task-management/services/task-repository';
import { TASK_STATUS } from '../../../shared/constants/app-constants';
import type { Task } from '../../task-management/types/task.types';

vi.mock('../../task-management/services/task-repository');

describe('SearchService', () => {
  let service: SearchService;

  const task = (overrides: Partial<Task> = {}): Task => ({
    id: '1',
    title: 'Fix login',
    description: '',
    status: TASK_STATUS.TODO,
    position: 0,
    tags: ['backend'],
    boardId: 'board1',
    createdAt: '2024-01-01T00:00:00Z',
    updatedAt: '2024-01-01T00:00:00Z',
    ...overrides,
  });

  beforeEach(() => {
    service = new SearchService();
    vi.clearAllMocks();
  });

  describe('endpoint selection', () => {
    it('should search within a board when text and board are given', async () => {
      const results = [task()];
      vi.spyOn(taskRepository, 'search').mockResolvedValue(results);

      const result = await service.searchTasks({ text: 'login', boardId: 'board1' });

      expect(result).toEqual(results);
      expect(taskRepository.search).toHaveBeenCalledWith('login', 'board1');
    });

    it('should search globally when text is given without a board', async () => {
      vi.spyOn(taskRepository, 'search').mockResolvedValue([task()]);

      await service.searchTasks({ text: 'login' });

      expect(taskRepository.search).toHaveBeenCalledWith('login', undefined);
    });

    it('should load all board tasks when only filters are given', async () => {
      const results = [task()];
      vi.spyOn(taskRepository, 'getByBoardId').mockResolvedValue(results);

      const result = await service.searchTasks({ text: '', boardId: 'board1', tags: ['backend'] });

      expect(result).toEqual(results);
      expect(taskRepository.getByBoardId).toHaveBeenCalledWith('board1');
      expect(taskRepository.search).not.toHaveBeenCalled();
    });

    it('should return nothing when filters are given without a board to scope to', async () => {
      const result = await service.searchTasks({ text: '', tags: ['backend'] });

      expect(result).toEqual([]);
      expect(taskRepository.search).not.toHaveBeenCalled();
      expect(taskRepository.getByBoardId).not.toHaveBeenCalled();
    });

    it('should not search for a single character without filters', async () => {
      const result = await service.searchTasks({ text: 'a', boardId: 'board1' });

      expect(result).toEqual([]);
      expect(taskRepository.search).not.toHaveBeenCalled();
      expect(taskRepository.getByBoardId).not.toHaveBeenCalled();
    });

    it('should ignore surrounding whitespace when judging the query length', async () => {
      const result = await service.searchTasks({ text: '   a   ', boardId: 'board1' });

      expect(result).toEqual([]);
      expect(taskRepository.search).not.toHaveBeenCalled();
    });
  });

  describe('client-side filtering', () => {
    it('should keep only tasks carrying one of the requested tags', async () => {
      vi.spyOn(taskRepository, 'search').mockResolvedValue([
        task({ id: '1', tags: ['backend'] }),
        task({ id: '2', tags: ['frontend'] }),
      ]);

      const result = await service.searchTasks({ text: 'login', tags: ['frontend'] });

      expect(result.map(t => t.id)).toEqual(['2']);
    });

    it('should match tags case-insensitively', async () => {
      vi.spyOn(taskRepository, 'search').mockResolvedValue([task({ tags: ['Backend'] })]);

      const result = await service.searchTasks({ text: 'login', tags: ['backend'] });

      expect(result).toHaveLength(1);
    });

    it('should keep only tasks in one of the requested statuses', async () => {
      vi.spyOn(taskRepository, 'search').mockResolvedValue([
        task({ id: '1', status: TASK_STATUS.TODO }),
        task({ id: '2', status: TASK_STATUS.DONE }),
      ]);

      const result = await service.searchTasks({ text: 'login', statuses: [TASK_STATUS.DONE] });

      expect(result.map(t => t.id)).toEqual(['2']);
    });

    it('should apply tag and status filters together', async () => {
      vi.spyOn(taskRepository, 'search').mockResolvedValue([
        task({ id: '1', tags: ['backend'], status: TASK_STATUS.TODO }),
        task({ id: '2', tags: ['backend'], status: TASK_STATUS.DONE }),
        task({ id: '3', tags: ['frontend'], status: TASK_STATUS.DONE }),
      ]);

      const result = await service.searchTasks({
        text: 'login',
        tags: ['backend'],
        statuses: [TASK_STATUS.DONE],
      });

      expect(result.map(t => t.id)).toEqual(['2']);
    });

    it('should leave results untouched when no filters are given', async () => {
      const results = [task({ id: '1' }), task({ id: '2' })];
      vi.spyOn(taskRepository, 'search').mockResolvedValue(results);

      const result = await service.searchTasks({ text: 'login' });

      expect(result).toEqual(results);
    });
  });

  it('should propagate repository errors to the caller', async () => {
    vi.spyOn(taskRepository, 'search').mockRejectedValue(new Error('Network error'));

    await expect(service.searchTasks({ text: 'login' })).rejects.toThrow('Network error');
  });
});
