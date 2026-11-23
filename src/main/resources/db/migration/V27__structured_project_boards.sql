-- Project boards become structured data rendered by the dashboard itself instead of an agent-made
-- HTML page: stages, groups, tasks with statuses and dependencies, and a progress history, kept as
-- one JSON document per project (boards are small and always read whole). The HTML-era columns go.
ALTER TABLE project_boards DROP CONSTRAINT ck_project_boards_progress;
ALTER TABLE project_boards
    DROP COLUMN content,
    DROP COLUMN done,
    DROP COLUMN total,
    DROP COLUMN in_progress,
    DROP COLUMN unit,
    DROP COLUMN stage;
ALTER TABLE project_boards ADD COLUMN title VARCHAR(300);
ALTER TABLE project_boards ADD COLUMN data JSONB NOT NULL DEFAULT '{}'::jsonb;
-- Rows from the HTML era carry no structured data to keep.
DELETE FROM project_boards;
