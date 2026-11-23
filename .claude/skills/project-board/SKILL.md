---
name: project-board
description: Use when a project in a repo with memory-mcp connected has a lot of tracked work (a roadmap, stages, many changes/tasks/MRs) and needs one live board of where it stands, or when the user asks for a project board / борда / progress dashboard, or when work tracked on an existing board changes status (a task started, merged, blocked on a decision). The board is platform UI - you fill in data (stages, groups, tasks, statuses, dependencies) with project_board_* tools; never build HTML for it and never save it as a REPORT.
---

# project-board: fill in the project's board

A project's **board** is part of the memory-mcp dashboard: at most one per project, rendered by the
platform itself - progress and forecast, "what to do now", stages, a task list, a dependency graph.
Its headline numbers show on the project page and the project card. **You only supply data.** No
HTML, no styling, no charts.

## When to create one

Create a board without being asked when a project's tracked work outgrows a list: a roadmap or
migration with stages, dozens of changes/tasks/MRs, dependencies between them. Say in one line that
you created it, with the link `/p/{project}/board`. For a one-off task with a handful of steps,
don't - that's what the agent task board (`agent-task-board` skill) is for.

## The model

- **stages** - ordered phases: `{key, title, description?}`.
- **groups** - workstreams/blocks/modules: `{key, title, description?, stage?}`.
- **tasks** - `{key, title, description?, group?, stage?, size?, status, dependsOn?, link?, note?}`:
  - `key` - stable id (a branch/change name, an issue key). Never rename keys of existing tasks.
  - `stage` defaults to the group's stage - set it only when a task differs from its group.
  - `size` - `S|M|L|XL` (1/2/4/8 points), default S.
  - `status` - `TODO`, `IN_PROGRESS`, `WAITING` (needs the **user's** decision - say what in
    `note`), `DONE`. Never READY/BLOCKED: the platform derives them from dependencies.
  - `dependsOn` - task keys, or a group key meaning that group's tasks of the same or an earlier
    stage. Cycles are rejected - depend on specific tasks to break them.
  - `link` - MR/issue URL (or a ref like `!42`); `note` - one line of current context.
  - `description` - what the task is about, markdown, short.
- History (burn-up, forecast) is recorded by the server on every change - don't send it, except
  `history` in `project_board_set` once to import a board's past.

Write titles, descriptions and notes in the user's language.

## The tools

- `project_board_set(projectScope, title, board, description?, createdBy?)` - create or replace the
  whole structure; `board` is a JSON string `{stages, groups, tasks}`. Keeps history and the
  `doneAt` of tasks already DONE. Use it to create the board and for big restructurings.
- `project_board_task_update(projectScope, taskKey, status?, note?, link?)` - the everyday update:
  started -> `IN_PROGRESS`, merged -> `DONE`, needs a decision -> `WAITING` with the question in
  `note`. Returns what became ready to start - mention it to the user.
- `project_board_tasks_upsert(projectScope, tasks, note?)` - add new tasks or replace whole tasks by
  key (scope or dependencies changed); `tasks` is a JSON array.
- `project_board_get(projectScope)` - the board with derived states; read it before restructuring
  and when the user asks what's next.
- `project_board_delete(projectScope)` - only after the user confirms.

`projectScope` and `createdBy` are derived as for `memory_save` (git repo name; `git config
user.name`/`user.email`) - never ask.

## Keep it true

- Update statuses as work happens - in the same turn a task starts, merges or gets stuck, not in a
  batch at the end.
- Never invent progress: a task is DONE when its result is merged/accepted, not when code is written.
- If you don't know a status, leave it TODO and say so in `note`.
- Never save a board as a `REPORT` memory entry and never write it to a local file.
