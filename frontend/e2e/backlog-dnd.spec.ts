import { test, expect } from './fixtures';
import { dragByHandle, dragWithKeyboard } from './helpers/drag';
import {
  cardTitles,
  category,
  categoryDragHandle,
  categoryNames,
  taskCard,
  taskDragHandle,
  uncategorized,
} from './helpers/locators';
import {
  expectCategoryOrder,
  expectPositionsFromZero,
  expectTaskState,
} from './helpers/persistence';
import { expectPositionStable, measureLayoutShift } from './helpers/stability';

/**
 * Drag and drop in the backlog — the riskiest area of the application.
 *
 * Tasks move between categories and back out again, and the categories
 * themselves reorder. Detaching is the case that fails silently: it requires an
 * explicit `null`, because the backend cannot tell an absent field from null in
 * a PATCH body.
 */
test.describe('Backlog drag and drop', () => {
  test.beforeEach(async ({ api, board }) => {
    const critical = await api.createCategory(board.id, 'Critical', 0);
    await api.createCategory(board.id, 'Later', 1);

    await api.createTask(board.id, {
      title: 'Categorised task',
      status: 'BACKLOG',
      position: 0,
      backlogCategoryId: critical.id,
    });
    await api.createTask(board.id, { title: 'Loose task', status: 'BACKLOG', position: 0 });
    await api.createTask(board.id, { title: 'Another loose task', status: 'BACKLOG', position: 1 });
  });

  test('moves a task into a category with the mouse', async ({ page, api, board, openBoard }) => {
    await openBoard('backlog');

    await dragByHandle(page, taskDragHandle(page, 'Loose task'), category(page, 'Later'));

    await expect.poll(async () => cardTitles(category(page, 'Later'))).toContain('Loose task');

    const later = (await api.getCategories(board.id)).find(c => c.name === 'Later');
    await expectTaskState(api, board.id, 'Loose task', { backlogCategoryId: later!.id });
  });

  test('moves a task out of uncategorized with the keyboard', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard('backlog');

    // Uncategorized sits below the categories, so moving up leaves it. How many
    // steps land in which category depends on how many cards are in between —
    // what matters here is that the keyboard can change a task's category at all.
    await dragWithKeyboard(page, taskDragHandle(page, 'Loose task'), 'up', 1);

    const categoryIds = (await api.getCategories(board.id)).map(c => c.id);
    await expect
      .poll(async () => {
        const id = (await api.getTasksByTitle(board.id)).get('Loose task')?.backlogCategoryId;
        return Boolean(id) && categoryIds.includes(id!);
      })
      .toBe(true);
  });

  test('detaches a task back to uncategorized', async ({ page, api, board, openBoard }) => {
    await openBoard('backlog');

    await dragByHandle(page, taskDragHandle(page, 'Categorised task'), uncategorized(page));

    await expect.poll(async () => cardTitles(uncategorized(page))).toContain('Categorised task');

    // The silent failure mode: sending `undefined` instead of `null` leaves the
    // task in its old category while the UI already shows it moved
    await expectTaskState(api, board.id, 'Categorised task', { backlogCategoryId: null });
  });

  test('renumbers the source category after a task leaves it', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    const critical = (await api.getCategories(board.id)).find(c => c.name === 'Critical')!;
    await api.createTask(board.id, {
      title: 'Second in critical',
      status: 'BACKLOG',
      position: 1,
      backlogCategoryId: critical.id,
    });

    await openBoard('backlog');
    await dragByHandle(page, taskDragHandle(page, 'Categorised task'), uncategorized(page));

    // The remaining task closes the gap rather than keeping position 1
    await expectTaskState(api, board.id, 'Second in critical', { position: 0 });
  });

  test('reorders categories by their drag handle', async ({ page, api, board, openBoard }) => {
    await openBoard('backlog');

    await expect.poll(async () => categoryNames(page)).toEqual(['Critical', 'Later']);

    await dragByHandle(page, categoryDragHandle(page, 'Critical'), category(page, 'Later'));

    await expect.poll(async () => categoryNames(page)).toEqual(['Later', 'Critical']);
    await expectCategoryOrder(api, board.id, ['Later', 'Critical']);

    await page.reload();
    await expect.poll(async () => categoryNames(page)).toEqual(['Later', 'Critical']);
  });

  test('reorders tasks within uncategorized and numbers them from zero', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard('backlog');

    await dragByHandle(
      page,
      taskDragHandle(page, 'Another loose task'),
      taskCard(page, 'Loose task')
    );

    await expect
      .poll(async () => cardTitles(uncategorized(page)))
      .toEqual(['Another loose task', 'Loose task']);
    await expectPositionsFromZero(api, board.id, ['Another loose task', 'Loose task']);
  });

  test('keeps the moved card in place after the drop', async ({ page, openBoard }) => {
    await openBoard('backlog');

    await dragByHandle(page, taskDragHandle(page, 'Loose task'), category(page, 'Later'));

    await expectPositionStable(taskCard(page, 'Loose task'), 'Loose task');
  });

  test('does not reflow the page when reordering within a container', async ({
    page,
    openBoard,
  }) => {
    await openBoard('backlog');

    // Reordering inside one container must not change any layout: moving a card
    // between containers legitimately resizes both, so that case is covered by
    // the position-stability check instead
    const shift = await measureLayoutShift(page, async () => {
      await dragByHandle(
        page,
        taskDragHandle(page, 'Another loose task'),
        taskCard(page, 'Loose task')
      );
    });

    expect(
      shift,
      `reordering caused a cumulative layout shift of ${shift.toFixed(3)}`
    ).toBeLessThan(0.1);
  });

  test('persists a category change across a reload', async ({ page, openBoard }) => {
    await openBoard('backlog');

    await dragByHandle(page, taskDragHandle(page, 'Loose task'), category(page, 'Later'));
    await page.reload();

    await expect.poll(async () => cardTitles(category(page, 'Later'))).toContain('Loose task');
  });

  test('promotes a backlog task to todo from the card action', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard('backlog');

    await taskCard(page, 'Loose task').hover();
    await taskCard(page, 'Loose task').getByRole('button', { name: 'To Todo' }).click();

    await expect(taskCard(page, 'Loose task')).toHaveCount(0);
    await expectTaskState(api, board.id, 'Loose task', { status: 'TODO' });
  });
});
