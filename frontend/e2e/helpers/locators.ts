import type { Locator, Page } from '@playwright/test';
import type { TaskStatus } from '../fixtures/api';
import { grabPoint } from './drag';

/**
 * Shared locators, so specs read as intent rather than as selector strings.
 *
 * Structural containers are addressed by test id, controls by their accessible
 * role and name — that way the specs also exercise the accessibility layer.
 */

/** A kanban column, addressed by the status it holds. */
export function column(page: Page, status: TaskStatus): Locator {
  return page.locator(`[data-testid="column"][data-status="${status}"]`);
}

/** A backlog category, addressed by its name. */
export function category(page: Page, name: string): Locator {
  return page.locator(`[data-testid="category"][data-category-name="${name}"]`);
}

/** The container holding backlog tasks without a category. */
export function uncategorized(page: Page): Locator {
  return page.getByTestId('uncategorized');
}

/** A task card anywhere on the page, addressed by its title. */
export function taskCard(page: Page, title: string): Locator {
  return page.locator(`[data-testid="task-card"][data-task-title="${title}"]`);
}

/**
 * Opens a task's detail modal.
 *
 * The click has to be aimed at a spot the hover action button does not cover.
 * On a board card that button overlaps even the heading, and because it stops
 * propagation the click would move the task to the backlog instead of opening
 * it — silently doing the wrong thing rather than failing.
 */
export async function openTask(page: Page, title: string): Promise<void> {
  const card = taskCard(page, title);
  const point = await grabPoint(card);
  await page.mouse.click(point.x, point.y);
}

/**
 * The draggable wrapper around a card — the element the sortable sensor is
 * attached to, and therefore the one keyboard drags need to focus.
 */
export function draggableTask(scope: Page | Locator, title: string): Locator {
  return scope.locator(`[data-testid="sortable-task"]:has([data-task-title="${title}"])`);
}

/** Titles of the cards inside a container, in DOM order. */
export async function cardTitles(container: Locator): Promise<string[]> {
  return container
    .locator('[data-testid="task-card"]')
    .evaluateAll(cards => cards.map(card => card.getAttribute('data-task-title') ?? ''));
}

/** Names of the backlog categories, in DOM order. */
export async function categoryNames(page: Page): Promise<string[]> {
  return page
    .locator('[data-testid="category"]')
    .evaluateAll(nodes => nodes.map(node => node.getAttribute('data-category-name') ?? ''));
}
