'use client';

import type { Ref } from 'react';
import { Task } from '@/types';

interface TaskCardViewProps {
  task: Task;
  onClick?: () => void;
  isDragging?: boolean;
  /**
   * Ref for the drag handle, provided by the sortable hook of the surrounding
   * list. Cards without it are not draggable — the archive, for instance.
   */
  dragHandleRef?: Ref<HTMLButtonElement>;
  actionButton?: {
    label: string;
    onClick: () => void;
    icon?: React.ReactNode;
  };
}

/**
 * Presentational task card.
 *
 * The card itself is not interactive: dragging happens on the handle, opening
 * on the title button, and any extra action on its own button. Making the card
 * a button as well would nest controls inside each other — which is both a WCAG
 * violation and the reason a click used to land on the wrong target.
 */
export function TaskCardView({
  task,
  onClick,
  isDragging = false,
  dragHandleRef,
  actionButton,
}: TaskCardViewProps) {
  const DRAGGING_OPACITY = 0.5;
  const MAX_VISIBLE_TAGS = 3;

  return (
    <div
      data-testid="task-card"
      data-task-id={task.id}
      data-task-title={task.title}
      style={{ opacity: isDragging ? DRAGGING_OPACITY : 1 }}
      className={`bg-white dark:bg-gray-700 rounded-xl p-4 shadow-sm hover:shadow-md transition-all border border-gray-200 dark:border-gray-600 group flex items-start gap-2 ${
        isDragging ? 'shadow-xl' : ''
      }`}
    >
      {dragHandleRef && (
        <button
          ref={dragHandleRef}
          data-testid="task-drag-handle"
          aria-label={`Drag ${task.title}`}
          className="flex-shrink-0 -ml-1 p-1 text-gray-300 hover:text-gray-500 dark:text-gray-500 dark:hover:text-gray-300 cursor-grab active:cursor-grabbing transition-colors"
        >
          <svg className="w-4 h-4" fill="currentColor" viewBox="0 0 16 16" aria-hidden="true">
            <circle cx="6" cy="4" r="1.4" />
            <circle cx="10" cy="4" r="1.4" />
            <circle cx="6" cy="8" r="1.4" />
            <circle cx="10" cy="8" r="1.4" />
            <circle cx="6" cy="12" r="1.4" />
            <circle cx="10" cy="12" r="1.4" />
          </svg>
        </button>
      )}

      <div className="flex-1 min-w-0">
        <div className="flex items-start gap-2 mb-2">
          <h3 className="flex-1 min-w-0 text-sm font-medium text-gray-900 dark:text-white">
            {onClick ? (
              <button
                onClick={onClick}
                className="text-left hover:underline focus:outline-none focus:ring-2 focus:ring-blue-500 rounded"
              >
                {task.title}
              </button>
            ) : (
              task.title
            )}
          </h3>
          {actionButton && (
            <button
              onClick={actionButton.onClick}
              // Shares the header row with the title, so the two can never
              // overlap — an overlay used to swallow clicks meant for the title.
              // Only the header narrows; description and tags keep full width.
              className="flex-shrink-0 opacity-0 pointer-events-none group-hover:opacity-100 group-hover:pointer-events-auto focus:opacity-100 focus:pointer-events-auto transition-opacity px-2 py-1 bg-blue-600 hover:bg-blue-700 text-white rounded text-xs font-medium flex items-center gap-1"
            >
              {actionButton.icon}
              {actionButton.label}
            </button>
          )}
        </div>
        {task.description && (
          <p className="text-xs text-gray-600 dark:text-gray-300 mb-3 line-clamp-2">
            {task.description}
          </p>
        )}
        {task.tags && task.tags.length > 0 && (
          <div className="flex flex-wrap gap-1">
            {task.tags.slice(0, MAX_VISIBLE_TAGS).map((tag, index) => (
              <span
                key={index}
                className="px-2 py-0.5 bg-gray-100 dark:bg-gray-600 text-gray-600 dark:text-gray-300 rounded-md text-xs font-medium"
              >
                {tag}
              </span>
            ))}
            {task.tags.length > MAX_VISIBLE_TAGS && (
              <span className="px-2 py-0.5 text-gray-500 dark:text-gray-400 text-xs font-medium">
                +{task.tags.length - MAX_VISIBLE_TAGS}
              </span>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
