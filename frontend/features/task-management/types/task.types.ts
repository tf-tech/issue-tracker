import { TASK_STATUS, type TaskStatus } from '../../../shared/constants/app-constants';

export interface Task {
  id: string;
  title: string;
  description: string;
  status: TaskStatus;
  position: number;
  tags: string[];
  boardId: string;
  backlogCategoryId?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateTaskRequest {
  title: string;
  description?: string;
  status: TaskStatus;
  position: number;
  tags?: string[];
  boardId: string;
  backlogCategoryId?: string;
}

/**
 * Partial task update.
 *
 * To detach a task from its category, `backlogCategoryId` must be sent as an
 * explicit `null`: the backend cannot distinguish an absent field from `null`
 * in a PATCH body and keeps the existing category when the field is omitted.
 */
export interface UpdateTaskRequest {
  title?: string;
  description?: string;
  status?: TaskStatus;
  position?: number;
  tags?: string[];
  backlogCategoryId?: string | null;
}

export { TASK_STATUS, type TaskStatus };
