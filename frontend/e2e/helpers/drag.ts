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
 * Finds a point inside the element that hit-tests to something non-interactive.
 *
 * The search runs in the browser over a grid rather than a handful of guessed
 * points: the hover action button sits top-right and covers a varying share of
 * the card depending on how tall its content makes it.
 */
export async function grabPoint(locator: Locator): Promise<Point> {
  // elementFromPoint works in viewport coordinates and returns null for
  // anything scrolled out of view
  await locator.scrollIntoViewIfNeeded();
  const box = await locator.boundingBox();
  if (!box) {
    throw new Error('Cannot drag an element that has no bounding box');
  }

  const point = await locator.page().evaluate(
    ([rect, selector]) => {
      const { x, y, width, height } = rect as {
        x: number;
        y: number;
        width: number;
        height: number;
      };
      const inset = 6;
      // Scan bottom-up and left-first: the action button lives top-right
      for (let row = 0.85; row >= 0.15; row -= 0.1) {
        for (let col = 0.15; col <= 0.85; col += 0.1) {
          const candidate = {
            x: Math.round(x + Math.max(inset, width * col)),
            y: Math.round(y + Math.max(inset, height * row)),
          };
          const element = document.elementFromPoint(candidate.x, candidate.y);
          if (element && !element.closest(selector as string)) {
            return candidate;
          }
        }
      }
      return null;
    },
    [box, INTERACTIVE_SELECTOR] as const
  );

  if (!point) {
    throw new Error(
      'Found no point on the element that is free of interactive elements — the ' +
        'hover action button may be covering all of it'
    );
  }
  return point;
}

/**
 * Drags an element that exposes an explicit drag handle, such as a backlog
 * category. Grabbing the container itself would either hit a card inside it or
 * be refused by `preventActivation`; the handle is the only valid grip.
 */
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
  // A handle activates immediately for mouse input, but holding costs nothing
  await page.waitForTimeout(ACTIVATION_HOLD_MS);

  const to = await dropPoint(page, target);

  await page.mouse.move(to.x, to.y, { steps: MOVE_STEPS });
  await page.mouse.move(to.x, to.y + 1, { steps: 2 });
  await page.mouse.up();
  await page.waitForTimeout(DROP_SETTLE_MS);
}

/**
 * Computes the drop point and fails loudly when it is off-screen.
 *
 * A drop outside the viewport silently does nothing — the pointer never reaches
 * the target and the drag ends where it began. That looks exactly like a broken
 * application, so it must be reported as a test setup problem instead.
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

/** Drags `source` onto `target` using real pointer events. */
export async function dragWithMouse(page: Page, source: Locator, target: Locator): Promise<void> {
  // Bring the target into view first, then the source — the grab point is read
  // last and must reflect the final scroll position
  await target.scrollIntoViewIfNeeded();
  const from = await grabPoint(source);

  await page.mouse.move(from.x, from.y);
  await page.mouse.down();
  // Hold still: moving before the delay elapses aborts the activation
  await page.waitForTimeout(ACTIVATION_HOLD_MS);

  const to = await dropPoint(page, target);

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
