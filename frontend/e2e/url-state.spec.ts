import { test, expect } from './fixtures';
import { taskCard } from './helpers/locators';

/**
 * Board and view live in the URL so a link restores the full state. Both
 * parameters travel together — a view without a board is meaningless.
 */
function urlState(url: string): { board: string | null; view: string | null } {
  const params = new URL(url).searchParams;
  return { board: params.get('board'), view: params.get('view') };
}

test.describe('URL state', () => {
  test('switching views updates the url and keeps the board', async ({
    page,
    board,
    openBoard,
  }) => {
    await openBoard();

    await page.getByRole('button', { name: 'Backlog' }).click();
    await expect(page.getByTestId('backlog-view')).toBeVisible();
    await expect.poll(() => urlState(page.url())).toEqual({ board: board.id, view: 'backlog' });

    await page.getByRole('button', { name: 'Archive' }).click();
    await expect(page.getByTestId('archive-view')).toBeVisible();
    await expect.poll(() => urlState(page.url())).toEqual({ board: board.id, view: 'archive' });
  });

  test('restores the view from the url on reload', async ({ page, board, openBoard }) => {
    await openBoard('backlog');
    await page.reload();

    await expect(page.getByTestId('backlog-view')).toBeVisible();
    await expect.poll(() => urlState(page.url())).toEqual({ board: board.id, view: 'backlog' });
  });

  test('keeps the current view when switching boards', async ({ page, api, openBoard }) => {
    const other = await api.createBoard('second-board');
    await api.createTask(other.id, { title: 'Elsewhere', status: 'BACKLOG', position: 0 });

    await openBoard('backlog');
    await page.getByRole('link', { name: other.name }).click();

    await expect(page.getByTestId('backlog-view')).toBeVisible();
    await expect(taskCard(page, 'Elsewhere')).toBeVisible();
    await expect.poll(() => urlState(page.url())).toEqual({ board: other.id, view: 'backlog' });

    await api.deleteBoard(other.id);
  });

  test('redirects to a board when none is given', async ({ page }) => {
    await page.goto('/');

    await expect(page.getByTestId('board-view')).toBeVisible();
    const state = urlState(page.url());
    expect(state.board).toMatch(/^[0-9a-f-]{36}$/);
    expect(state.view).toBe('board');
  });
});
