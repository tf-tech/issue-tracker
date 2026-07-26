import { Client } from 'pg';

/**
 * Direct database access, used for the one thing the API cannot express:
 * back-dating `updated_at`.
 *
 * The archive view only shows tasks that have been DONE for longer than
 * ARCHIVE_THRESHOLD_DAYS, and the backend stamps `updatedAt` with `Instant.now()`
 * on every write (TaskService.updateTask), so an old task cannot be created
 * through the API.
 */
const CONNECTION = {
  host: process.env.E2E_DB_HOST ?? 'localhost',
  port: Number(process.env.E2E_DB_PORT ?? 5432),
  database: process.env.E2E_DB_NAME ?? 'issuetracker',
  user: process.env.E2E_DB_USER ?? 'postgres',
  password: process.env.E2E_DB_PASSWORD ?? 'postgres',
};

async function withClient<T>(operation: (client: Client) => Promise<T>): Promise<T> {
  const client = new Client(CONNECTION);
  await client.connect();
  try {
    return await operation(client);
  } finally {
    await client.end();
  }
}

/** Moves a task's `updated_at` into the past so the archive view picks it up. */
export async function backdateTask(taskId: string, days: number): Promise<void> {
  await withClient(client =>
    client.query(
      `UPDATE tasks SET updated_at = CURRENT_TIMESTAMP - ($1 || ' days')::interval WHERE id = $2`,
      [String(days), taskId]
    )
  );
}
