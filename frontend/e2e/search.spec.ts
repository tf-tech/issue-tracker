import { test, expect } from './fixtures';

/**
 * Task search.
 *
 * The chips carry resolved values — a board chip holds the board's UUID, a
 * status chip the enum value — while showing the human-readable label. Which
 * endpoint gets called depends on the combination: free text searches, chips
 * alone fall back to listing the board's tasks and filtering on the client.
 */
test.describe('Task search', () => {
  test.beforeEach(async ({ api, board }) => {
    await api.createTask(board.id, {
      title: 'Searchable login bug',
      description: 'Something about authentication',
      status: 'TODO',
      position: 0,
      tags: ['backend', 'urgent'],
    });
    await api.createTask(board.id, {
      title: 'Unrelated layout work',
      status: 'DONE',
      position: 0,
      tags: ['frontend'],
    });
  });

  test('finds a task by free text within the board', async ({ page, openBoard }) => {
    await openBoard();

    await page.getByTestId('search-input').fill('login');

    const results = page.getByTestId('search-results');
    await expect(results).toBeVisible();
    await expect(results.getByTestId('search-result')).toHaveCount(1);
    await expect(results).toContainText('Searchable login bug');
  });

  test('starts with the current board as a chip', async ({ page, board, openBoard }) => {
    await openBoard();

    const boardChip = page.locator('[data-testid="query-chip"][data-chip-type="board"]');
    await expect(boardChip).toContainText(board.name);
  });

  test('filters by a tag chip without free text', async ({ page, openBoard }) => {
    await openBoard();

    const input = page.getByTestId('search-input');
    await input.fill('Tag:urgent');
    await input.press('Enter');

    await expect(page.locator('[data-testid="query-chip"][data-chip-type="tag"]')).toContainText(
      'urgent'
    );

    const results = page.getByTestId('search-results');
    await expect(results.getByTestId('search-result')).toHaveCount(1);
    await expect(results).toContainText('Searchable login bug');
  });

  test('filters by a status chip', async ({ page, openBoard }) => {
    await openBoard();

    const input = page.getByTestId('search-input');
    await input.fill('Status:Done');
    await input.press('Enter');

    await expect(page.locator('[data-testid="query-chip"][data-chip-type="status"]')).toContainText(
      'Done'
    );

    const results = page.getByTestId('search-results');
    await expect(results.getByTestId('search-result')).toHaveCount(1);
    await expect(results).toContainText('Unrelated layout work');
  });

  test('suggests field names while typing', async ({ page, openBoard }) => {
    await openBoard();

    await page.getByTestId('search-input').fill('Ta');

    await expect(page.getByTestId('search-suggestion').first()).toContainText('Tag:');
  });

  test('opens a result in the task modal', async ({ page, openBoard }) => {
    await openBoard();

    await page.getByTestId('search-input').fill('login');
    await page.getByTestId('search-result').first().click();

    await expect(page.getByTestId('task-modal')).toBeVisible();
    await expect(page.getByTestId('task-modal')).toContainText('Searchable login bug');
  });

  test('focuses the search with the keyboard shortcut', async ({ page, openBoard }) => {
    await openBoard();

    await page.keyboard.press('ControlOrMeta+k');

    await expect(page.getByTestId('search-input')).toBeFocused();
  });

  test('clears the query with escape', async ({ page, openBoard }) => {
    await openBoard();

    const input = page.getByTestId('search-input');
    await input.fill('login');
    await expect(page.getByTestId('search-results')).toBeVisible();

    await input.press('Escape');

    await expect(input).toHaveValue('');
    await expect(page.getByTestId('search-results')).toHaveCount(0);
  });

  test('removes the last chip with backspace on an empty input', async ({ page, openBoard }) => {
    await openBoard();

    const input = page.getByTestId('search-input');
    await input.fill('Tag:urgent');
    await input.press('Enter');
    await expect(page.getByTestId('query-chip')).toHaveCount(2);

    await input.press('Backspace');

    await expect(page.getByTestId('query-chip')).toHaveCount(1);
  });

  test('searches across all boards once the board chip is gone', async ({
    page,
    api,
    openBoard,
  }) => {
    const other = await api.createBoard('other-search-board');
    await api.createTask(other.id, {
      title: 'Searchable login bug elsewhere',
      status: 'TODO',
      position: 0,
    });

    await openBoard();

    const input = page.getByTestId('search-input');
    // Backspace on an empty input drops the pre-selected board chip
    await input.press('Backspace');
    await expect(page.getByTestId('query-chip')).toHaveCount(0);

    await input.fill('Searchable login bug');

    await expect
      .poll(async () => page.getByTestId('search-result').count())
      .toBeGreaterThanOrEqual(2);

    await api.deleteBoard(other.id);
  });
});
