import AxeBuilder from '@axe-core/playwright';
import { test, expect } from './fixtures';
import { openTask } from './helpers/locators';

/**
 * Accessibility checks against WCAG 2.1 A and AA.
 *
 * This matters beyond compliance here: drag and drop is only operable without a
 * mouse because @dnd-kit exposes it through roles and announcements, so the
 * accessibility layer carries a core feature.
 *
 * There are no accepted violations: KNOWN_VIOLATIONS is empty and every rule is
 * enforced. It exists as a named list so that accepting one in future is a
 * visible, deliberate act rather than a silently loosened assertion.
 */
const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

/** Accepted violations. Empty on purpose — adding one needs a reason in writing. */
const KNOWN_VIOLATIONS: string[] = [];

async function unexpectedViolations(builder: AxeBuilder): Promise<string[]> {
  const results = await builder.withTags(WCAG_TAGS).analyze();
  return results.violations
    .filter(violation => !KNOWN_VIOLATIONS.includes(violation.id))
    .map(violation => `${violation.id} (${violation.impact}): ${violation.help}`);
}

test.describe('Accessibility', () => {
  test.beforeEach(async ({ api, board }) => {
    await api.createCategory(board.id, 'Critical', 0);
    await api.createTask(board.id, {
      title: 'Accessible task',
      description: 'With a description',
      status: 'TODO',
      position: 0,
      tags: ['a11y'],
    });
    await api.createTask(board.id, { title: 'Backlog item', status: 'BACKLOG', position: 0 });
  });

  for (const view of ['board', 'backlog', 'archive'] as const) {
    test(`raises no new violations in the ${view} view`, async ({ page, openBoard }) => {
      await openBoard(view);

      expect(await unexpectedViolations(new AxeBuilder({ page }))).toEqual([]);
    });
  }

  test('raises no new violations in the task modal', async ({ page, openBoard }) => {
    await openBoard();
    await openTask(page, 'Accessible task');
    await expect(page.getByTestId('task-modal')).toBeVisible();

    expect(
      await unexpectedViolations(new AxeBuilder({ page }).include('[data-testid="task-modal"]'))
    ).toEqual([]);
  });

  test('raises no new violations in the create board dialog', async ({ page, openBoard }) => {
    await openBoard();
    await page.getByRole('button', { name: '+ New Board' }).click();
    await expect(page.getByTestId('create-board-modal')).toBeVisible();

    expect(
      await unexpectedViolations(
        new AxeBuilder({ page }).include('[data-testid="create-board-modal"]')
      )
    ).toEqual([]);
  });

  test('exposes the drag handle to keyboard users', async ({ page, openBoard }) => {
    await openBoard();

    const handle = page.getByTestId('task-drag-handle').first();
    await expect(handle).toHaveAttribute('aria-roledescription', 'draggable');
    await expect(handle).toHaveAccessibleName(/Drag /);

    // The wrapper must stay plain: a focusable role="button" around the card
    // would nest every control inside it
    const wrapper = page.getByTestId('sortable-task').first();
    await expect(wrapper).not.toHaveAttribute('role', 'button');
  });

  test.describe('dark theme', () => {
    // axe only measures the active theme, so contrast has to be checked twice
    test.use({ colorScheme: 'dark' });

    for (const view of ['board', 'backlog'] as const) {
      test(`raises no violations in the ${view} view`, async ({ page, openBoard }) => {
        await openBoard(view);

        expect(await unexpectedViolations(new AxeBuilder({ page }))).toEqual([]);
      });
    }
  });

  test('gives the drag handle a large enough hit area', async ({ page, openBoard }) => {
    await openBoard();

    const box = await page.getByTestId('task-drag-handle').first().boundingBox();
    // Below the 24px minimum of WCAG 2.2 target size (minimum) a handle becomes
    // hard to hit, especially on touch
    expect(box!.width).toBeGreaterThanOrEqual(24);
    expect(box!.height).toBeGreaterThanOrEqual(24);
  });

  test('reaches the search field by keyboard alone', async ({ page, openBoard }) => {
    await openBoard();

    await page.keyboard.press('ControlOrMeta+k');
    await expect(page.getByTestId('search-input')).toBeFocused();
  });
});
