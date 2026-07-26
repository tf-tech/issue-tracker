import type { Locator, Page } from '@playwright/test';

/**
 * Drag helpers.
 *
 * Everything draggable in this application exposes an explicit handle — task
 * cards and backlog categories alike. That keeps these helpers simple: a handle
 * activates the sensor immediately, with no hold time, and there is no question
 * of where to grab, because grabbing anywhere else is not meant to work.
 */

/** Intermediate moves drive collision detection against the drop targets. */
const MOVE_STEPS = 20;

/** Time for the drop animation and the follow-up requests to settle. */
export const DROP_SETTLE_MS = 700;

interface Point {
  x: number;
  y: number;
}

/**
 * Computes the drop point and fails loudly when it is off-screen.
 *
 * A drop outside the viewport silently does nothing — the pointer never reaches
 * the target and the drag ends where it began, which looks exactly like a broken
 * application. Better to report it as a test setup problem.
 */
async function dropPoint(page: Page, target: Locator): Promise<Point> {
  const box = await target.boundingBox();
  if (!box) {
    throw new Error('Drop target has no bounding box');
  }

  const viewport = page.viewportSize();
  // Aim near the target's top edge: its centre may sit far down a tall,
  // mostly empty container
  const point = {
    x: box.x + box.width / 2,
    y: box.y + Math.min(box.height / 2, 80),
  };

  if (viewport && (point.y < 0 || point.y > viewport.height)) {
    throw new Error(
      `Drop point y=${Math.round(point.y)} lies outside the ${viewport.height}px viewport. ` +
        'Scroll the target into view before starting the drag, or use fewer fixtures.'
    );
  }
  return point;
}

/** Drags an element onto `target` by its handle, using real pointer events. */
export async function dragByHandle(page: Page, handle: Locator, target: Locator): Promise<void> {
  await target.scrollIntoViewIfNeeded();
  await handle.scrollIntoViewIfNeeded();

  const box = await handle.boundingBox();
  if (!box) {
    throw new Error('Drag handle has no bounding box');
  }
  const from = { x: box.x + box.width / 2, y: box.y + box.height / 2 };

  await page.mouse.move(from.x, from.y);
  await page.mouse.down();
  // One small move activates the sensor; a handle needs no hold time
  await page.mouse.move(from.x + 6, from.y + 6, { steps: 4 });

  const to = await dropPoint(page, target);
  await page.mouse.move(to.x, to.y, { steps: MOVE_STEPS });
  // A second move at the destination gives collision detection a stable frame
  await page.mouse.move(to.x, to.y + 1, { steps: 2 });

  await page.mouse.up();
  await page.waitForTimeout(DROP_SETTLE_MS);
}

/**
 * Drags with the keyboard: space to pick up, arrows to move, space to drop.
 *
 * A first-class user path — @dnd-kit announces it on the handle via
 * aria-description — and it needs no pointer coordinates at all.
 */
export async function dragWithKeyboard(
  page: Page,
  handle: Locator,
  direction: 'up' | 'down' | 'left' | 'right',
  steps: number
): Promise<void> {
  const key = `Arrow${direction[0].toUpperCase()}${direction.slice(1)}`;

  await handle.focus();
  await page.keyboard.press('Space');
  for (let i = 0; i < steps; i++) {
    await page.keyboard.press(key);
    // Each move re-runs collision detection; without a beat they coalesce
    await page.waitForTimeout(150);
  }
  await page.keyboard.press('Space');
  await page.waitForTimeout(DROP_SETTLE_MS);
}
