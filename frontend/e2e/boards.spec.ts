import { test, expect } from './fixtures';

test.describe('Board management', () => {
  test('creates a board and switches to it', async ({ page, board, openBoard }) => {
    await openBoard();

    await page.getByRole('button', { name: '+ New Board' }).click();
    const dialog = page.getByTestId('create-board-modal');
    await expect(dialog).toBeVisible();

    const name = `created-${board.id.slice(0, 8)}`;
    await dialog.getByLabel(/Board Name/i).fill(name);
    await dialog.getByLabel(/Description/i).fill('Made by a test');
    await dialog.getByRole('button', { name: /Create/i }).click();

    // Creating navigates to the new board
    await expect(page.getByRole('heading', { name, level: 1 })).toBeVisible();
    await expect(page).toHaveURL(/view=board/);
  });

  test('renames a board and keeps its description', async ({ page, api, board, openBoard }) => {
    await openBoard();

    await page.getByRole('link', { name: board.name }).hover();
    await page
      .getByRole('link', { name: board.name })
      .locator('..')
      .getByRole('button', { name: 'Edit board' })
      .click();

    const dialog = page.getByTestId('edit-board-modal');
    await dialog.getByLabel(/Board Name/i).fill('Renamed board');
    await dialog.getByRole('button', { name: /Save/i }).click();

    await expect(page.getByRole('heading', { name: 'Renamed board', level: 1 })).toBeVisible();

    // The update endpoint replaces the board, so the description has to be sent
    // along with the new name or it would be dropped
    await expect
      .poll(async () => api.getBoard(board.id))
      .toMatchObject({ name: 'Renamed board', description: 'Created by an end-to-end test' });
  });

  test('filters the board list by name', async ({ page, api, openBoard }) => {
    const other = await api.createBoard('zzz-unrelated-board');
    await openBoard();

    await expect(page.getByRole('link', { name: other.name })).toBeVisible();

    await page.getByPlaceholder('Filter boards...').fill('zzz-unrelated');

    await expect(page.getByRole('link', { name: other.name })).toBeVisible();
    await expect(page.locator('nav').getByRole('link')).toHaveCount(1);

    await api.deleteBoard(other.id);
  });

  test('deletes a board after confirmation', async ({ page, api, openBoard }) => {
    const doomed = await api.createBoard('board-to-delete');
    await openBoard();

    await page.getByRole('link', { name: doomed.name }).hover();
    await page
      .getByRole('link', { name: doomed.name })
      .locator('..')
      .getByRole('button', { name: 'Delete board' })
      .click();

    const confirm = page.getByTestId('confirm-dialog');
    await expect(confirm).toBeVisible();
    await confirm.getByRole('button', { name: /Delete/i }).click();

    await expect(page.getByRole('link', { name: doomed.name })).toHaveCount(0);
  });
});
