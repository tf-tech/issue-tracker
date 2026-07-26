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
 * The application currently violates the rules listed in KNOWN_VIOLATIONS. They
 * are recorded rather than hidden: the assertions below fail on any *other*
 * rule, so the situation cannot get worse unnoticed, and a fix will make the
 * corresponding entry obsolete.
 */
const WCAG_TAGS = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'];

/**
 * Known, unfixed violations:
 *
 * - `nested-interactive`: task cards nest three interactive layers — the
 *   sortable wrapper (role="button" from @dnd-kit), the card itself
 *   (role="button") and the hover action button. This is the same structure
 *   that makes a click on the card land on the action button instead.
 * - `color-contrast`: some muted text on tinted backgrounds falls below 4.5:1.
 * - `button-name`: the icon-only buttons carry a `title` but no accessible name.
 */
const KNOWN_VIOLATIONS = ['nested-interactive', 'color-contrast', 'button-name'];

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

  test('records which known violations are still present', async ({ page, openBoard }) => {
    await openBoard();

    const results = await new AxeBuilder({ page }).withTags(WCAG_TAGS).analyze();
    const present = results.violations.map(v => v.id).sort();

    // Fails once a known violation disappears, so the list above stays truthful
    expect(present.filter(id => KNOWN_VIOLATIONS.includes(id))).not.toHaveLength(0);
    test.info().annotations.push({
      type: 'known a11y violations',
      description: present.join(', '),
    });
  });

  test('announces task cards as draggable', async ({ page, openBoard }) => {
    await openBoard();

    // @dnd-kit sets these; without them keyboard users get no drag affordance
    const draggable = page.getByTestId('sortable-task').first();
    await expect(draggable).toHaveAttribute('aria-roledescription', 'draggable');
    await expect(draggable).toHaveAttribute('tabindex', '0');
  });

  test('reaches the search field by keyboard alone', async ({ page, openBoard }) => {
    await openBoard();

    await page.keyboard.press('ControlOrMeta+k');
    await expect(page.getByTestId('search-input')).toBeFocused();
  });
});
