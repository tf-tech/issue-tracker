import { expect } from '@playwright/test';
import type { ApiClient, ApiTask } from '../fixtures/api';

/**
 * Assertions against persisted state.
 *
 * A drop fires one PATCH per affected task, in parallel and without awaiting
 * them, so the server state trails the UI by a moment. Reading the API once
 * right after a drag races those requests — these helpers poll instead.
 */

const TIMEOUT_MS = 5_000;

/** Waits until the given task matches the expected fields. */
export async function expectTaskState(
  api: ApiClient,
  boardId: string,
  title: string,
  expected: Partial<Pick<ApiTask, 'status' | 'position' | 'backlogCategoryId'>>
): Promise<void> {
  await expect
    .poll(
      async () => {
        const task = (await api.getTasksByTitle(boardId)).get(title);
        if (!task) return null;
        return Object.fromEntries(
          Object.keys(expected).map(key => [key, task[key as keyof ApiTask]])
        );
      },
      { timeout: TIMEOUT_MS, message: `task "${title}" never reached the expected state` }
    )
    .toEqual(expected);
}

/** Waits until the tasks of a category are numbered 0, 1, 2, … in the given order. */
export async function expectPositionsFromZero(
  api: ApiClient,
  boardId: string,
  titlesInOrder: string[]
): Promise<void> {
  await expect
    .poll(
      async () => {
        const tasks = await api.getTasksByTitle(boardId);
        return titlesInOrder.map(title => tasks.get(title)?.position);
      },
      {
        timeout: TIMEOUT_MS,
        message: 'positions were not recalculated from 0 across the affected tasks',
      }
    )
    .toEqual(titlesInOrder.map((_, index) => index));
}

/** Waits until the categories carry the expected order. */
export async function expectCategoryOrder(
  api: ApiClient,
  boardId: string,
  namesInOrder: string[]
): Promise<void> {
  await expect
    .poll(
      async () => {
        const categories = await api.getCategories(boardId);
        return [...categories].sort((a, b) => a.position - b.position).map(c => c.name);
      },
      { timeout: TIMEOUT_MS, message: 'categories never reached the expected order' }
    )
    .toEqual(namesInOrder);
}
