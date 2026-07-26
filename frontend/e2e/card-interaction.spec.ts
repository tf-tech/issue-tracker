import { test, expect } from './fixtures';
import { dragByHandle } from './helpers/drag';
import { column, openTask, taskCard, taskDragHandle } from './helpers/locators';
import { expectTaskState } from './helpers/persistence';

/**
 * How a card responds to being clicked and grabbed.
 *
 * These guard a defect that used to be silent: the hover action button sat on
 * top of the card, so a click meant to open a task moved it to the backlog
 * instead. Dragging and opening are now separate targets — the handle and the
 * title — and the action button no longer overlaps either.
 */
test.describe('Card interaction', () => {
  test.beforeEach(async ({ api, board }) => {
    await api.createTask(board.id, { title: 'Short', status: 'TODO', position: 0 });
    await api.createTask(board.id, {
      title: 'With description and tags',
      description: 'Some longer text that makes the card taller',
      status: 'TODO',
      position: 1,
      tags: ['one', 'two'],
    });
  });

  for (const title of ['Short', 'With description and tags']) {
    test(`clicking the title of "${title}" opens it instead of moving it`, async ({
      page,
      api,
      board,
      openBoard,
    }) => {
      await openBoard();

      await openTask(page, title);

      await expect(page.getByTestId('task-modal')).toBeVisible();
      // The status must be untouched — this is what used to break
      await expectTaskState(api, board.id, title, { status: 'TODO' });
    });
  }

  test('the action button does not cover the title', async ({ page, openBoard }) => {
    await openBoard();

    const card = taskCard(page, 'Short');
    await card.hover();

    const titleBox = await card.getByRole('button', { name: 'Short', exact: true }).boundingBox();
    const actionBox = await card.getByRole('button', { name: 'To Backlog' }).boundingBox();

    const overlaps =
      titleBox!.x < actionBox!.x + actionBox!.width &&
      titleBox!.x + titleBox!.width > actionBox!.x &&
      titleBox!.y < actionBox!.y + actionBox!.height &&
      titleBox!.y + titleBox!.height > actionBox!.y;
    expect(overlaps, 'the action button overlaps the title again').toBe(false);
  });

  test('dragging works from the handle', async ({ page, api, board, openBoard }) => {
    await openBoard();

    await dragByHandle(page, taskDragHandle(page, 'Short'), column(page, 'DONE'));

    await expectTaskState(api, board.id, 'Short', { status: 'DONE' });
  });

  test('the card body is not a drag source', async ({ page, api, board, openBoard }) => {
    await openBoard();

    // Press and travel starting on the description, away from any control
    const description = taskCard(page, 'With description and tags').locator('p');
    const box = await description.boundingBox();
    await page.mouse.move(box!.x + box!.width / 2, box!.y + box!.height / 2);
    await page.mouse.down();
    await page.waitForTimeout(300);
    const target = await column(page, 'DONE').boundingBox();
    await page.mouse.move(target!.x + target!.width / 2, target!.y + 60, { steps: 20 });
    await page.mouse.up();
    await page.waitForTimeout(700);

    // Nothing moved: only the handle starts a drag
    await expectTaskState(api, board.id, 'With description and tags', { status: 'TODO' });
  });

  test('the handle reaches the drop target by keyboard', async ({
    page,
    api,
    board,
    openBoard,
  }) => {
    await openBoard();

    await taskDragHandle(page, 'Short').focus();
    await expect(taskDragHandle(page, 'Short')).toBeFocused();

    await page.keyboard.press('Space');
    await page.keyboard.press('ArrowRight');
    await page.waitForTimeout(150);
    await page.keyboard.press('Space');
    await page.waitForTimeout(700);

    await expectTaskState(api, board.id, 'Short', { status: 'IN_PROGRESS' });
  });
});
