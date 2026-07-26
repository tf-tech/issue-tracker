import { taskRepository } from '../../task-management/services/task-repository';
import { MIN_SEARCH_QUERY_LENGTH } from '../../../shared/constants/app-constants';
import type { TaskStatus } from '../../../shared/constants/app-constants';
import type { Task } from '../../task-management/types/task.types';

/**
 * A search request as assembled by the search UI.
 *
 * `boardId` is a board UUID, not a board name — the caller resolves the name
 * shown in a chip to its ID before searching.
 */
export interface TaskSearchRequest {
  text: string;
  boardId?: string;
  tags?: string[];
  statuses?: TaskStatus[];
}

/**
 * Service for search business logic.
 *
 * Picks the matching backend endpoint and applies the filters the API does not
 * support (tags, status) on the client.
 */
export class SearchService {
  /**
   * Searches tasks. Returns an empty list when the request would match
   * everything — i.e. no usable free text and no filters to narrow it down.
   */
  async searchTasks(request: TaskSearchRequest): Promise<Task[]> {
    const text = request.text.trim();
    const hasSearchableText = text.length >= MIN_SEARCH_QUERY_LENGTH;
    const hasFilters = Boolean(request.tags?.length) || Boolean(request.statuses?.length);

    if (!hasSearchableText && !hasFilters) {
      return [];
    }

    const results = await this.fetchCandidates(text, hasSearchableText, request.boardId);
    return this.applyFilters(results, request);
  }

  /**
   * Fetches the result set the filters are applied to:
   * - free text, board given    → board-scoped search
   * - free text, no board       → global search
   * - filters only, board given → all tasks of that board
   * - filters only, no board    → nothing to scope to
   */
  private async fetchCandidates(
    text: string,
    hasSearchableText: boolean,
    boardId?: string
  ): Promise<Task[]> {
    if (hasSearchableText) {
      return taskRepository.search(text, boardId);
    }
    if (boardId) {
      return taskRepository.getByBoardId(boardId);
    }
    return [];
  }

  /**
   * Filters by tags and status on the client — the search API supports neither.
   * Tag matching is case-insensitive, status values are compared exactly.
   */
  private applyFilters(tasks: Task[], request: TaskSearchRequest): Task[] {
    let filtered = tasks;

    if (request.tags?.length) {
      const wanted = request.tags.map(tag => tag.toLowerCase());
      filtered = filtered.filter(task => task.tags.some(tag => wanted.includes(tag.toLowerCase())));
    }

    if (request.statuses?.length) {
      const wanted = request.statuses;
      filtered = filtered.filter(task => wanted.includes(task.status));
    }

    return filtered;
  }
}

export const searchService = new SearchService();
