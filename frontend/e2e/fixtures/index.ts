import { test as base, expect } from '@playwright/test';
import { ApiClient, type ApiBoard } from './api';

interface Fixtures {
  api: ApiClient;
  /**
   * A board that exists only for the current test and is removed afterwards.
   *
   * Isolating per board — rather than resetting the database — keeps tests
   * parallelisable and leaves the sample data from V2__sample_data.sql intact.
   */
  board: ApiBoard;
  /** Opens the app on the test's own board in the given view. */
  openBoard: (view?: 'board' | 'backlog' | 'archive') => Promise<void>;
}

export const test = base.extend<Fixtures>({
  api: async ({ request }, use) => {
    await use(new ApiClient(request));
  },

  board: async ({ api }, use, testInfo) => {
    const board = await api.createBoard(`e2e-${testInfo.testId}`, 'Created by an end-to-end test');
    await use(board);
    await api.deleteBoard(board.id);
  },

  openBoard: async ({ page, board }, use) => {
    await use(async (view = 'board') => {
      await page.goto(`/?board=${board.id}&view=${view}`);
      await expect(page.getByTestId('app-shell')).toBeVisible();
      // Wait for the view itself: boards, tasks and categories load in separate
      // requests, so the shell appears well before the content is there
      await expect(page.getByTestId(`${view}-view`)).toBeVisible();
      if (view === 'backlog') {
        await expect(page.getByTestId('uncategorized')).toBeVisible();
      }
    });
  },
});

export { expect } from '@playwright/test';
export type { ApiTask, ApiCategory, TaskStatus } from './api';
