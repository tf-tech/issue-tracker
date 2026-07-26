'use client';

import { useState, useEffect, useCallback, useRef } from 'react';
import { Board, Task, TaskStatus, UpdateTaskRequest } from '@/types';
import { TASK_STATUS } from '@/shared/constants/app-constants';
import {
  filterActiveTasksByStatus,
  sortTasksByPosition,
} from '@/features/task-management/services/task-filters';
import { Column } from './Column';
import { DragDropProvider } from '@dnd-kit/react';
import type { DragDropEventHandlers } from '@dnd-kit/react';
import { defaultPreset, PointerSensor, KeyboardSensor } from '@dnd-kit/dom';
import { move } from '@dnd-kit/helpers';
import { TaskModal } from '@/shared/components';

interface BoardViewProps {
  board: Board;
  tasks: Task[];
  onCreateTask: (title: string, status: TaskStatus, description?: string) => void;
  onUpdateTask: (taskId: string, updates: UpdateTaskRequest) => void;
  onDeleteTask: (taskId: string) => void;
}

const COLUMNS = [
  { status: TASK_STATUS.TODO, title: 'To Do', color: 'blue' },
  { status: TASK_STATUS.IN_PROGRESS, title: 'In Progress', color: 'yellow' },
  { status: TASK_STATUS.READY_FOR_DEPLOYMENT, title: 'Ready for Deployment', color: 'purple' },
  { status: TASK_STATUS.DONE, title: 'Done', color: 'green' },
];

const sensors = [PointerSensor, KeyboardSensor];

export function BoardView({ tasks, onCreateTask, onUpdateTask, onDeleteTask }: BoardViewProps) {
  const [selectedTask, setSelectedTask] = useState<Task | null>(null);
  const [tasksByStatus, setTasksByStatus] = useState<Record<TaskStatus, Task[]>>(
    {} as Record<TaskStatus, Task[]>
  );
  const snapshot = useRef<Record<TaskStatus, Task[]>>({} as Record<TaskStatus, Task[]>);
  const isDragging = useRef(false);

  // Organize tasks by status for drag & drop
  useEffect(() => {
    // Skip if currently dragging to avoid overwriting optimistic updates
    if (isDragging.current) {
      return;
    }

    // Long-finished work belongs to the archive view, not to the Done column
    const organized = Object.fromEntries(
      Object.values(TASK_STATUS).map(status => [
        status,
        sortTasksByPosition(filterActiveTasksByStatus(tasks, status)),
      ])
    ) as Record<TaskStatus, Task[]>;

    // eslint-disable-next-line react-hooks/set-state-in-effect
    setTasksByStatus(organized);
  }, [tasks]);

  const handleDragStart = useCallback<DragDropEventHandlers['onDragStart']>(
    _event => {
      isDragging.current = true;
      // Snapshot current state
      snapshot.current = JSON.parse(JSON.stringify(tasksByStatus));
    },
    [tasksByStatus]
  );

  const handleDragOver = useCallback<DragDropEventHandlers['onDragOver']>(event => {
    const { source } = event.operation;

    // Only handle task movements
    if (source && source.type === 'task') {
      setTasksByStatus(current => move(current, event));
    }
  }, []);

  const handleDragEnd = useCallback<DragDropEventHandlers['onDragEnd']>(
    event => {
      if (event.canceled) {
        setTasksByStatus(snapshot.current);
        isDragging.current = false;
        return;
      }

      const { source } = event.operation;
      if (!source) return;

      // Simplified approach: iterate current state (after move() updated it) and save positions
      // Only send updates for tasks that actually changed to avoid clearing backlogCategoryId
      const updates: Array<{ id: string; updates: UpdateTaskRequest }> = [];

      Object.entries(tasksByStatus).forEach(([status, tasks]) => {
        tasks.forEach((task, index) => {
          const statusAsEnum = status as TaskStatus;
          const positionChanged = task.position !== index;
          const statusChanged = task.status !== statusAsEnum;

          // Skip if nothing changed
          if (!positionChanged && !statusChanged) {
            return;
          }

          const taskUpdates: UpdateTaskRequest = {
            position: index,
            backlogCategoryId: task.backlogCategoryId, // Always preserve this
          };

          // Only include status if it changed
          if (statusChanged) {
            taskUpdates.status = statusAsEnum;
          }

          updates.push({
            id: task.id,
            updates: taskUpdates,
          });
        });
      });

      // Execute all updates
      updates.forEach(({ id, updates: taskUpdates }) => {
        onUpdateTask(id, taskUpdates);
      });

      // Reset dragging flag after a short delay to allow updates to process
      const DRAG_END_DELAY_MS = 100;
      setTimeout(() => {
        isDragging.current = false;
      }, DRAG_END_DELAY_MS);
    },
    [tasksByStatus, onUpdateTask]
  );

  return (
    <>
      <DragDropProvider
        plugins={defaultPreset.plugins}
        sensors={sensors}
        onDragStart={handleDragStart}
        onDragOver={handleDragOver}
        onDragEnd={handleDragEnd}
      >
        <div data-testid="board-view" className="max-w-7xl mx-auto px-6 py-8">
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6 items-stretch">
            {COLUMNS.map(column => (
              <Column
                key={column.status}
                title={column.title}
                status={column.status}
                color={column.color}
                tasks={tasksByStatus[column.status] || []}
                onCreateTask={onCreateTask}
                onUpdateTask={onUpdateTask}
                onDeleteTask={onDeleteTask}
                onTaskClick={setSelectedTask}
              />
            ))}
          </div>
        </div>
      </DragDropProvider>

      {selectedTask &&
        (() => {
          // Find the current version of the selected task
          const currentTask = tasks.find(t => t.id === selectedTask.id);
          if (!currentTask) {
            // Task was deleted, close modal
            setSelectedTask(null);
            return null;
          }
          return (
            <TaskModal
              task={currentTask}
              isOpen={true}
              onClose={() => setSelectedTask(null)}
              onUpdate={onUpdateTask}
              onDelete={onDeleteTask}
            />
          );
        })()}
    </>
  );
}
