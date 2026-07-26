import type { Locator, Page } from '@playwright/test';
import type { TaskStatus } from '../fixtures/api';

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

/** The drag handle of a task card — the only spot a drag can start. */
export function taskDragHandle(page: Page, title: string): Locator {
  return taskCard(page, title).getByTestId('task-drag-handle');
}

/** The drag handle of a backlog category. */
export function categoryDragHandle(page: Page, name: string): Locator {
  return category(page, name).getByTestId('category-drag-handle');
}

/** Opens a task's detail modal through its title button. */
export async function openTask(page: Page, title: string): Promise<void> {
  await taskCard(page, title).getByRole('button', { name: title, exact: true }).click();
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
