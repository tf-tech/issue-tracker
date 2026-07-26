import { test, expect } from './fixtures';
import { backdateTask } from './fixtures/db';
import { openTask, taskCard } from './helpers/locators';

/**
 * The archive is a filtered view, not separate storage: it lists tasks that
 * have been DONE for longer than the threshold. Since the backend stamps
 * `updatedAt` on every write, such a task cannot be produced through the API —
 * the fixtures back-date it directly in the database.
 */
const ARCHIVE_THRESHOLD_DAYS = 7;

test.describe('Archive view', () => {
  test('lists tasks that have been done for longer than the threshold', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    const old = await api.createTask(board.id, {
      title: 'Long finished',
      status: 'DONE',
      position: 0,
    });
    await api.createTask(board.id, { title: 'Just finished', status: 'DONE', position: 1 });
    await backdateTask(old.id, ARCHIVE_THRESHOLD_DAYS + 1);

    await openBoard('archive');

    await expect(taskCard(page, 'Long finished')).toBeVisible();
    // Recently completed work stays on the board
    await expect(taskCard(page, 'Just finished')).toHaveCount(0);
  });

  test('keeps unfinished tasks out of the archive', async ({ page, api, board, openBoard }) => {
    const todo = await api.createTask(board.id, {
      title: 'Still open',
      status: 'TODO',
      position: 0,
    });
    await backdateTask(todo.id, ARCHIVE_THRESHOLD_DAYS + 5);

    await openBoard('archive');

    await expect(page.getByTestId('archive-view')).toContainText('No completed tasks yet');
  });

  test('searches within archived tasks', async ({ page, api, board, openBoard }) => {
    const first = await api.createTask(board.id, {
      title: 'Archived authentication work',
      status: 'DONE',
      position: 0,
    });
    const second = await api.createTask(board.id, {
      title: 'Archived layout work',
      status: 'DONE',
      position: 1,
    });
    await backdateTask(first.id, ARCHIVE_THRESHOLD_DAYS + 2);
    await backdateTask(second.id, ARCHIVE_THRESHOLD_DAYS + 2);

    await openBoard('archive');
    await expect(page.getByTestId('task-card')).toHaveCount(2);

    await page.getByPlaceholder('Search completed tasks...').fill('authentication');

    await expect(page.getByTestId('task-card')).toHaveCount(1);
    await expect(taskCard(page, 'Archived authentication work')).toBeVisible();
  });

  test('opens an archived task and shows its details', async ({ page, api, board, openBoard }) => {
    const archived = await api.createTask(board.id, {
      title: 'Finished feature',
      description: 'What was done',
      status: 'DONE',
      position: 0,
    });
    await backdateTask(archived.id, ARCHIVE_THRESHOLD_DAYS + 3);

    await openBoard('archive');
    await openTask(page, 'Finished feature');

    const modal = page.getByTestId('task-modal');
    await expect(modal).toBeVisible();
    await expect(modal).toContainText('What was done');
    await expect(modal).toContainText('Status: DONE');

    // Note: the archive currently offers no way to restore a task. The cards
    // render without an action button and the modal only displays the status,
    // so a task that reaches the archive cannot be moved back from here.
  });

  test('archives a task once it has been done long enough', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    const task = await api.createTask(board.id, {
      title: 'Ages ago',
      status: 'DONE',
      position: 0,
    });

    await openBoard('archive');
    await expect(page.getByTestId('archive-view')).toContainText('No completed tasks yet');

    await backdateTask(task.id, ARCHIVE_THRESHOLD_DAYS + 1);
    await page.reload();

    await expect(taskCard(page, 'Ages ago')).toBeVisible();
  });
});
