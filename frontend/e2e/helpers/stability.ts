import { expect, type Locator, type Page } from '@playwright/test';

/**
 * Layout-stability helpers.
 *
 * The git history carries five fixes against drag-and-drop symptoms
 * (1a66608 "prevent visual jumping", 9f554d7 "recalculate all positions",
 * 11a141b "update positions of ALL affected tasks", …). The failure mode is
 * always the same: after the drop the card briefly snaps back to where it came
 * from and then travels to its new place. Functional assertions run after
 * everything settled and miss it entirely — these helpers do not.
 */

/** Movement below this many pixels is rendering noise, not a jump. */
const STABLE_TOLERANCE_PX = 2;

/**
 * Cumulative layout shift above this is treated as a jump. Google's "good"
 * threshold for a whole page load is 0.1; a single drop should stay well under it.
 */
const MAX_LAYOUT_SHIFT = 0.1;

interface Box {
  x: number;
  y: number;
}

/**
 * Samples an element's position repeatedly and returns how far it moved between
 * the first and the furthest sample.
 */
export async function measurePositionDrift(
  locator: Locator,
  { samples = 10, intervalMs = 100 }: { samples?: number; intervalMs?: number } = {}
): Promise<number> {
  const positions: Box[] = [];

  for (let i = 0; i < samples; i++) {
    const box = await locator.boundingBox();
    if (box) {
      positions.push({ x: box.x, y: box.y });
    }
    await locator.page().waitForTimeout(intervalMs);
  }

  if (positions.length < 2) {
    throw new Error('Element disappeared while sampling its position');
  }

  const [first] = positions;
  return Math.max(
    ...positions.map(p => Math.max(Math.abs(p.x - first.x), Math.abs(p.y - first.y)))
  );
}

/**
 * Asserts that an element stays put — used right after a drop to catch the card
 * snapping back.
 */
export async function expectPositionStable(locator: Locator, label: string): Promise<void> {
  const drift = await measurePositionDrift(locator);
  expect(
    drift,
    `"${label}" moved ${drift.toFixed(1)}px after settling — it should stay put`
  ).toBeLessThan(STABLE_TOLERANCE_PX);
}

/** A window this long without any shift means the page has stopped moving. */
const QUIET_PERIOD_MS = 300;

/** Giving up on quiet is fine — a busy page still gets measured, just noisily. */
const QUIET_TIMEOUT_MS = 5000;

/**
 * Waits until the page stops shifting on its own.
 *
 * Without this the measurement starts while the initial render is still
 * settling, and those late shifts are counted as if the action had caused them.
 * On a fast machine they land before the observer starts and the test passes; on
 * a slower CI runner they do not, which is what made this measurement flaky.
 */
async function waitForLayoutQuiet(page: Page): Promise<void> {
  await page.evaluate(() => {
    const state = { lastShiftAt: window.performance.now() };
    (window as unknown as { __layoutQuiet: typeof state }).__layoutQuiet = state;

    new PerformanceObserver(list => {
      if (list.getEntries().length > 0) {
        state.lastShiftAt = window.performance.now();
      }
    }).observe({ type: 'layout-shift', buffered: false });
  });

  const deadline = Date.now() + QUIET_TIMEOUT_MS;
  while (Date.now() < deadline) {
    const quietFor = await page.evaluate(
      () =>
        window.performance.now() -
        (window as unknown as { __layoutQuiet: { lastShiftAt: number } }).__layoutQuiet.lastShiftAt
    );
    if (quietFor >= QUIET_PERIOD_MS) {
      return;
    }
    await page.waitForTimeout(50);
  }
}

/**
 * Records layout shifts while `action` runs.
 *
 * `hadRecentInput` is deliberately not filtered out: the browser marks shifts
 * within 500ms of user input as expected, which is exactly the window a
 * post-drop jump falls into.
 */
export async function measureLayoutShift(page: Page, action: () => Promise<void>): Promise<number> {
  await waitForLayoutQuiet(page);

  await page.evaluate(() => {
    const state = { total: 0 };
    (window as unknown as { __layoutShift: typeof state }).__layoutShift = state;

    const observer = new PerformanceObserver(list => {
      for (const entry of list.getEntries()) {
        state.total += (entry as PerformanceEntry & { value: number }).value;
      }
    });
    observer.observe({ type: 'layout-shift', buffered: false });
  });

  await action();

  return page.evaluate(
    () => (window as unknown as { __layoutShift?: { total: number } }).__layoutShift?.total ?? 0
  );
}

/** Asserts that an interaction did not visibly reflow the page. */
export async function expectNoLayoutShift(
  page: Page,
  label: string,
  action: () => Promise<void>
): Promise<void> {
  const shift = await measureLayoutShift(page, action);
  expect(shift, `"${label}" caused a cumulative layout shift of ${shift.toFixed(3)}`).toBeLessThan(
    MAX_LAYOUT_SHIFT
  );
}
