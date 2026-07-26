/**
 * Shared type barrel.
 *
 * The types themselves live with the feature that owns them; this module only
 * re-exports them so cross-feature consumers have a single import path.
 */

export type { TaskStatus } from '@/shared/constants/app-constants';

export type {
  Task,
  CreateTaskRequest,
  UpdateTaskRequest,
} from '@/features/task-management/types/task.types';

export type {
  Board,
  CreateBoardRequest,
  UpdateBoardRequest,
} from '@/features/board-management/types/board.types';

export type {
  BacklogCategory,
  UpdateCategoryRequest as UpdateBacklogCategoryRequest,
} from '@/features/backlog-categories/types/category.types';

import type { CreateCategoryRequest } from '@/features/backlog-categories/types/category.types';

/** Category creation payload for callers that pass the board ID separately. */
export type CreateBacklogCategoryRequest = Omit<CreateCategoryRequest, 'boardId'>;
