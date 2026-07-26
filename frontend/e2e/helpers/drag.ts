import type { Locator, Page } from '@playwright/test';

/**
 * Drag helpers built around how @dnd-kit/dom actually activates a drag.
 *
 * Two rules from its PointerSensor defaults drive everything here:
 *
 * 1. `preventActivation` aborts when the pointer goes down on an interactive
 *    element — `isInteractiveElement` matches `closest('button, input, select,
 *    textarea, a[href], [contenteditable]')`. Task cards render a hover action
 *    button ("To Backlog" / "To Todo") that sits over the card with `opacity-0`,
 *    so it is invisible but still hit-tested. Grabbing the geometric centre of a
 *    small card lands on that button and the drag never starts.
 *
 * 2. Without a drag handle the sensor applies
 *    `Delay({ value: 200, tolerance: 10 })` plus `Distance({ value: 5 })`.
 *    The pointer therefore has to stay down for 200ms before travelling.
 *    Category headers do have a handle and activate immediately, but holding
 *    briefly is harmless there.
 */

/** Matches @dnd-kit's own definition of an interactive element. */
const INTERACTIVE_SELECTOR =
  'input:not([disabled]), select:not([disabled]), textarea:not([disabled]), button:not([disabled]), a[href], [contenteditable]:not([contenteditable="false"])';

/** Must exceed the sensor's 200ms activation delay. */
const ACTIVATION_HOLD_MS = 260;

/** Intermediate moves drive collision detection against the drop targets. */
const MOVE_STEPS = 20;

/** Time for the drop animation and the follow-up requests to settle. */
export const DROP_SETTLE_MS = 700;

interface Point {
  x: number;
  y: number;
}

/**
 * Finds a point inside the element that is not covered by an interactive
 * element, scanning downwards from the centre.
 */
async function grabPoint(locator: Locator): Promise<Point> {
  const box = await locator.boundingBox();
  if (!box) {
    throw new Error('Cannot drag an element that has no bounding box');
  }

  const candidates: Point[] = [
    { x: box.x + box.width / 2, y: box.y + box.height / 2 },
    { x: box.x + box.width / 2, y: box.y + box.height * 0.75 },
    { x: box.x + box.width * 0.25, y: box.y + box.height * 0.75 },
    { x: box.x + box.width * 0.25, y: box.y + box.height / 2 },
    { x: box.x + 12, y: box.y + box.height - 8 },
  ];

  for (const candidate of candidates) {
    const blocked = await locator.page().evaluate(
      ([point, selector]) => {
        const element = document.elementFromPoint((point as Point).x, (point as Point).y);
        return element ? Boolean(element.closest(selector as string)) : true;
      },
      [candidate, INTERACTIVE_SELECTOR] as const
    );
    if (!blocked) {
      return candidate;
    }
  }

  throw new Error('Every candidate grab point is covered by an interactive element');
}

/** Drags `source` onto `target` using real pointer events. */
export async function dragWithMouse(page: Page, source: Locator, target: Locator): Promise<void> {
  const from = await grabPoint(source);

  await page.mouse.move(from.x, from.y);
  await page.mouse.down();
  // Hold still: moving before the delay elapses aborts the activation
  await page.waitForTimeout(ACTIVATION_HOLD_MS);

  // Read the target only once the drag is live; the layout may have shifted
  const targetBox = await target.boundingBox();
  if (!targetBox) {
    throw new Error('Drop target has no bounding box');
  }
  // Aim slightly below the target's top edge — its centre may be far below the
  // list when the container is tall and mostly empty
  const to = {
    x: targetBox.x + targetBox.width / 2,
    y: targetBox.y + Math.min(targetBox.height / 2, 120),
  };

  await page.mouse.move(to.x, to.y, { steps: MOVE_STEPS });
  // A second move at the destination gives collision detection a stable frame
  await page.mouse.move(to.x, to.y + 1, { steps: 2 });

  await page.mouse.up();
  await page.waitForTimeout(DROP_SETTLE_MS);
}

/**
 * Drags `source` with the keyboard: space to pick up, arrows to move, space to drop.
 *
 * A first-class user path — @dnd-kit announces it via aria-description — and it
 * bypasses pointer activation entirely.
 */
export async function dragWithKeyboard(
  page: Page,
  source: Locator,
  direction: 'up' | 'down' | 'left' | 'right',
  steps: number
): Promise<void> {
  const key = `Arrow${direction[0].toUpperCase()}${direction.slice(1)}`;

  await source.focus();
  await page.keyboard.press('Space');
  for (let i = 0; i < steps; i++) {
    await page.keyboard.press(key);
    // Each move re-runs collision detection; without a beat they coalesce
    await page.waitForTimeout(150);
  }
  await page.keyboard.press('Space');
  await page.waitForTimeout(DROP_SETTLE_MS);
}
