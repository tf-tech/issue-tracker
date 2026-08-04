import { test, expect } from './fixtures';
import { column, openTask, taskCard } from './helpers/locators';
import { expectTaskState } from './helpers/persistence';

test.describe('Task management', () => {
  test('creates a task in a column', async ({ page, api, board, openBoard }) => {
    await openBoard();

    // The column adds tasks through an inline form rather than the modal
    await column(page, 'TODO').getByRole('button', { name: 'Add task' }).click();
    await column(page, 'TODO').getByPlaceholder('Task title...').fill('Freshly created');
    await column(page, 'TODO').getByRole('button', { name: 'Add', exact: true }).click();

    await expect(column(page, 'TODO').getByTestId('task-card')).toHaveText([/Freshly created/]);
    await expectTaskState(api, board.id, 'Freshly created', { status: 'TODO' });
  });

  test('edits a task through the modal', async ({ page, api, board, openBoard }) => {
    await api.createTask(board.id, {
      title: 'Original title',
      description: 'Original description',
      status: 'TODO',
      position: 0,
    });
    await openBoard();

    await openTask(page, 'Original title');
    const modal = page.getByTestId('task-modal');
    await expect(modal).toBeVisible();

    await modal.getByRole('button', { name: 'Edit' }).click();
    await modal.getByPlaceholder('Task title').fill('Updated title');
    await modal.getByRole('button', { name: 'Save' }).click();

    await expect(taskCard(page, 'Updated title')).toBeVisible();
    await expect
      .poll(async () => (await api.getTasksByTitle(board.id)).has('Updated title'))
      .toBe(true);
  });

  test('adds a tag to a task', async ({ page, api, board, openBoard }) => {
    await api.createTask(board.id, { title: 'Needs tags', status: 'TODO', position: 0 });
    await openBoard();

    await openTask(page, 'Needs tags');
    const modal = page.getByTestId('task-modal');
    await modal.getByRole('button', { name: 'Edit' }).click();

    const tagInput = modal.getByPlaceholder('Add tags...');
    await tagInput.fill('urgent');
    await tagInput.press('Enter');
    await modal.getByRole('button', { name: 'Save' }).click();

    await expect
      .poll(async () => (await api.getTasksByTitle(board.id)).get('Needs tags')?.tags)
      .toContain('urgent');
  });

  test('deletes a task after confirmation', async ({ page, api, board, openBoard }) => {
    await api.createTask(board.id, { title: 'To be deleted', status: 'TODO', position: 0 });
    await openBoard();

    await openTask(page, 'To be deleted');
    await page.getByTestId('task-modal').getByRole('button', { name: 'Delete' }).click();

    const confirm = page.getByTestId('confirm-dialog');
    await expect(confirm).toBeVisible();
    await confirm.getByRole('button', { name: 'Delete' }).click();

    await expect(taskCard(page, 'To be deleted')).toHaveCount(0);
    await expect.poll(async () => (await api.getTasks(board.id)).length).toBe(0);
  });

  test('removes the card immediately and keeps it gone', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await api.createTask(board.id, { title: 'Optimistic delete', status: 'TODO', position: 0 });
    await api.createTask(board.id, { title: 'Stays put', status: 'TODO', position: 1 });
    await openBoard();

    await openTask(page, 'Optimistic delete');
    await page.getByTestId('task-modal').getByRole('button', { name: 'Delete' }).click();
    await page.getByTestId('confirm-dialog').getByRole('button', { name: 'Delete' }).click();

    // The optimistic update removes the card before the request completes; it
    // must not reappear once the response arrives
    await expect(taskCard(page, 'Optimistic delete')).toHaveCount(0);
    await page.waitForTimeout(1000);
    await expect(taskCard(page, 'Optimistic delete')).toHaveCount(0);
    await expect(taskCard(page, 'Stays put')).toBeVisible();
    await expect.poll(async () => (await api.getTasks(board.id)).length).toBe(1);
  });

  test('moves a task to the backlog and back to todo', async ({ page, api, board, openBoard }) => {
    await api.createTask(board.id, { title: 'Round trip', status: 'TODO', position: 0 });
    await openBoard();

    await taskCard(page, 'Round trip').hover();
    await taskCard(page, 'Round trip').getByRole('button', { name: 'To Backlog' }).click();
    await expectTaskState(api, board.id, 'Round trip', { status: 'BACKLOG' });

    // `exact` matters: without it this also matches the "To Backlog" button on a
    // task card, and the click fails whenever a card is still on the board.
    await page.getByRole('button', { name: 'Backlog', exact: true }).click();
    await taskCard(page, 'Round trip').hover();
    await taskCard(page, 'Round trip').getByRole('button', { name: 'To Todo' }).click();

    await expectTaskState(api, board.id, 'Round trip', { status: 'TODO' });
  });
});
