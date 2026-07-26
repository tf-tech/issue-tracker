'use client';

import { useState } from 'react';
import { Task, UpdateTaskRequest } from '@/types';
import { TASK_STATUS } from '@/shared/constants/app-constants';
import { filterArchivableTasks } from '@/features/task-management/services/task-filters';
import { TaskCardView } from '../TaskCardView';
import { TaskModal } from '@/shared/components';

interface ArchiveViewProps {
  tasks: Task[];
  onUpdateTask: (taskId: string, updates: UpdateTaskRequest) => void;
  onDeleteTask: (taskId: string) => void;
}

export function ArchiveView({ tasks, onUpdateTask, onDeleteTask }: ArchiveViewProps) {
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedTask, setSelectedTask] = useState<Task | null>(null);

  // Note: selectedTask syncing removed - parent re-renders with updated task

  // Helper function to format date correctly
  const formatDate = (dateStr: string) => {
    try {
      const date = new Date(dateStr);
      // Check if date is valid
      if (isNaN(date.getTime())) {
        return 'Invalid date';
      }
      return date.toLocaleDateString('de-DE', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
      });
    } catch {
      return 'Invalid date';
    }
  };

  // Most recently completed first — unlike every other view, which orders by position
  const completedTasks = filterArchivableTasks(tasks).sort(
    (a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime()
  );

  const filteredTasks = searchQuery
    ? completedTasks.filter(
        task =>
          task.title.toLowerCase().includes(searchQuery.toLowerCase()) ||
          task.description.toLowerCase().includes(searchQuery.toLowerCase()) ||
          task.tags.some(tag => tag.toLowerCase().includes(searchQuery.toLowerCase()))
      )
    : completedTasks;

  return (
    <div data-testid="archive-view" className="max-w-6xl mx-auto px-6 py-8">
      <div className="bg-white/50 dark:bg-gray-800/50 rounded-2xl p-6 backdrop-blur-sm border border-gray-200 dark:border-gray-700">
        <div className="flex items-center justify-between mb-6">
          <div>
            <h2 className="text-xl font-semibold text-gray-900 dark:text-white">Archive</h2>
            <p className="text-sm text-gray-600 dark:text-gray-400 mt-1">
              {filteredTasks.length} completed {filteredTasks.length === 1 ? 'task' : 'tasks'}
            </p>
          </div>
        </div>

        {/* Search Bar */}
        <div className="mb-6">
          <input
            type="text"
            value={searchQuery}
            onChange={e => setSearchQuery(e.target.value)}
            placeholder="Search completed tasks..."
            className="w-full px-4 py-2 bg-white dark:bg-gray-700 border border-gray-200 dark:border-gray-600 rounded-lg text-sm text-gray-900 dark:text-white placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-blue-500"
          />
        </div>

        {/* Task List */}
        <div className="space-y-3">
          {filteredTasks.map(task => (
            <div key={task.id} className="flex items-start gap-3">
              <div className="flex-1">
                <TaskCardView
                  task={task}
                  isDragging={false}
                  onClick={() => setSelectedTask(task)}
                  actionButton={{
                    label: 'Restore',
                    onClick: () => onUpdateTask(task.id, { status: TASK_STATUS.TODO }),
                    icon: (
                      <svg
                        className="w-3 h-3"
                        fill="none"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        strokeWidth="2"
                        viewBox="0 0 24 24"
                        stroke="currentColor"
                      >
                        <path d="M3 10h10a5 5 0 015 5v2M3 10l4-4M3 10l4 4" />
                      </svg>
                    ),
                  }}
                />
              </div>
              <div className="text-xs text-gray-500 dark:text-gray-400 mt-2">
                {formatDate(task.updatedAt)}
              </div>
            </div>
          ))}

          {filteredTasks.length === 0 && (
            <div className="text-center py-12 text-gray-500 dark:text-gray-400">
              <p className="text-sm">
                {searchQuery ? 'No tasks found matching your search' : 'No completed tasks yet'}
              </p>
            </div>
          )}
        </div>
      </div>

      {selectedTask && (
        <TaskModal
          task={selectedTask}
          isOpen={true}
          onClose={() => setSelectedTask(null)}
          onUpdate={onUpdateTask}
          onDelete={onDeleteTask}
        />
      )}
    </div>
  );
}
