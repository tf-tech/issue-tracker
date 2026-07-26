import type { APIRequestContext } from '@playwright/test';

export type TaskStatus = 'BACKLOG' | 'TODO' | 'IN_PROGRESS' | 'READY_FOR_DEPLOYMENT' | 'DONE';

export interface ApiBoard {
  id: string;
  name: string;
  description?: string;
}

export interface ApiTask {
  id: string;
  boardId: string;
  title: string;
  description: string;
  status: TaskStatus;
  position: number;
  tags: string[];
  backlogCategoryId: string | null;
  updatedAt: string;
}

export interface ApiCategory {
  id: string;
  boardId: string;
  name: string;
  position: number;
}

/**
 * Thin API wrapper for building test data.
 *
 * Tests use this to arrange state instead of clicking through the UI — clicking
 * is what the test itself is supposed to verify, not a prerequisite for it.
 */
export class ApiClient {
  constructor(private readonly request: APIRequestContext) {}

  async createBoard(name: string, description?: string): Promise<ApiBoard> {
    const response = await this.request.post('/api/boards', {
      data: { name, description },
    });
    if (!response.ok()) {
      throw new Error(`Failed to create board: ${response.status()} ${await response.text()}`);
    }
    return response.json();
  }

  async getBoard(id: string): Promise<ApiBoard> {
    const response = await this.request.get(`/api/boards/${id}`);
    if (!response.ok()) {
      throw new Error(`Failed to load board: ${response.status()}`);
    }
    return response.json();
  }

  async deleteBoard(id: string): Promise<void> {
    // Cascades to tasks and categories, so this is the only cleanup a test needs
    await this.request.delete(`/api/boards/${id}`);
  }

  async createTask(
    boardId: string,
    task: {
      title: string;
      description?: string;
      status: TaskStatus;
      position: number;
      tags?: string[];
      backlogCategoryId?: string;
    }
  ): Promise<ApiTask> {
    const response = await this.request.post(`/api/boards/${boardId}/tasks`, { data: task });
    if (!response.ok()) {
      throw new Error(`Failed to create task: ${response.status()} ${await response.text()}`);
    }
    return response.json();
  }

  async getTasks(boardId: string): Promise<ApiTask[]> {
    const response = await this.request.get(`/api/boards/${boardId}/tasks`);
    if (!response.ok()) {
      throw new Error(`Failed to load tasks: ${response.status()}`);
    }
    return response.json();
  }

  /** Loads a board's tasks keyed by title — the shape most assertions need. */
  async getTasksByTitle(boardId: string): Promise<Map<string, ApiTask>> {
    const tasks = await this.getTasks(boardId);
    return new Map(tasks.map(task => [task.title, task]));
  }

  async createCategory(boardId: string, name: string, position: number): Promise<ApiCategory> {
    const response = await this.request.post(`/api/boards/${boardId}/backlog-categories`, {
      data: { name, position },
    });
    if (!response.ok()) {
      throw new Error(`Failed to create category: ${response.status()} ${await response.text()}`);
    }
    return response.json();
  }

  async getCategories(boardId: string): Promise<ApiCategory[]> {
    const response = await this.request.get(`/api/boards/${boardId}/backlog-categories`);
    if (!response.ok()) {
      throw new Error(`Failed to load categories: ${response.status()}`);
    }
    return response.json();
  }
}
