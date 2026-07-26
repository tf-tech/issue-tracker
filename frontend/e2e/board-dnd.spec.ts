import { test, expect } from './fixtures';
import { dragByHandle, dragWithKeyboard } from './helpers/drag';
import { cardTitles, column, taskCard, taskDragHandle } from './helpers/locators';
import { expectPositionStable, measureLayoutShift } from './helpers/stability';

/**
 * Drag and drop on the kanban board.
 *
 * The column cases run twice — once with the mouse, once with the keyboard.
 * Both are real user paths (@dnd-kit announces the keyboard one via
 * aria-description) and they go through different sensors into the same
 * onDragEnd logic.
 */
test.describe('Board drag and drop', () => {
  test.beforeEach(async ({ api, board }) => {
    await api.createTask(board.id, { title: 'First todo', status: 'TODO', position: 0 });
    await api.createTask(board.id, { title: 'Second todo', status: 'TODO', position: 1 });
    await api.createTask(board.id, { title: 'Third todo', status: 'TODO', position: 2 });
    await api.createTask(board.id, { title: 'Running task', status: 'IN_PROGRESS', position: 0 });
  });

  test('moves a task to another column with the mouse', async ({ page, api, board, openBoard }) => {
    await openBoard();

    await dragByHandle(page, taskDragHandle(page, 'First todo'), column(page, 'DONE'));

    await expect(column(page, 'DONE').getByTestId('task-card')).toHaveText([/First todo/]);

    const tasks = await api.getTasksByTitle(board.id);
    expect(tasks.get('First todo')?.status).toBe('DONE');
  });

  test('moves a task to another column with the keyboard', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard();

    // Columns run left to right: TODO -> IN_PROGRESS
    await dragWithKeyboard(page, taskDragHandle(page, 'First todo'), 'right', 1);

    const tasks = await api.getTasksByTitle(board.id);
    expect(tasks.get('First todo')?.status).toBe('IN_PROGRESS');
  });

  test('reorders tasks within a column and numbers them from zero', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard();

    await dragByHandle(page, taskDragHandle(page, 'Third todo'), taskCard(page, 'First todo'));

    await expect
      .poll(async () => cardTitles(column(page, 'TODO')))
      .toEqual(['Third todo', 'First todo', 'Second todo']);

    // Positions are recalculated from 0 for every affected task, never adjusted
    // relatively — the rule 9f554d7 and 11a141b established
    const tasks = await api.getTasksByTitle(board.id);
    const positions = ['Third todo', 'First todo', 'Second todo'].map(
      title => tasks.get(title)?.position
    );
    expect(positions).toEqual([0, 1, 2]);
  });

  test('keeps the moved card in place after the drop', async ({ page, openBoard }) => {
    await openBoard();

    await dragByHandle(page, taskDragHandle(page, 'First todo'), column(page, 'DONE'));

    // Guards the symptom 1a66608 fixed: the card snapping back to its old
    // column and then travelling to the new one
    await expectPositionStable(taskCard(page, 'First todo'), 'First todo');
  });

  test('does not reflow the page while dragging', async ({ page, openBoard }) => {
    await openBoard();

    const shift = await measureLayoutShift(page, async () => {
      await dragByHandle(page, taskDragHandle(page, 'First todo'), column(page, 'DONE'));
    });

    expect(shift, `dragging caused a cumulative layout shift of ${shift.toFixed(3)}`).toBeLessThan(
      0.1
    );
  });

  test('persists the new column across a reload', async ({ page, openBoard }) => {
    await openBoard();

    await dragByHandle(page, taskDragHandle(page, 'First todo'), column(page, 'DONE'));
    await page.reload();

    await expect(column(page, 'DONE').getByTestId('task-card')).toHaveText([/First todo/]);
    await expect(column(page, 'TODO').getByTestId('task-card')).toHaveCount(2);
  });

  test('moves a task back to the backlog from the column action', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard();

    await taskCard(page, 'First todo').hover();
    await taskCard(page, 'First todo').getByRole('button', { name: 'To Backlog' }).click();

    await expect(column(page, 'TODO').getByTestId('task-card')).toHaveCount(2);

    const tasks = await api.getTasksByTitle(board.id);
    expect(tasks.get('First todo')?.status).toBe('BACKLOG');
  });
});
