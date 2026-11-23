---
name: project-board
description: Use when a project in a repo with memory-mcp connected has a lot of tracked work (a roadmap, stages, many changes/tasks/MRs) and needs one live dashboard of where it stands, or when the user asks for a project board / борда / dashboard of progress, or asks to update an existing board. Builds a self-contained HTML board and saves it with project_board_save so it shows on the project page and its progress shows on the project card. Never save a board as a REPORT memory entry and never write it to a local file.
---

# project-board: one live dashboard per project

A project's **board** is its own entity in memory-mcp, not a memory entry: at most one per
project, shown at the top of the project page (`/p/{project}`), full screen at
`/p/{project}/board`, and its progress numbers appear on the project's card in the project list.

## When to create one

Create a board without being asked when the project's tracked work outgrows a list: a roadmap or
migration with stages, dozens of changes/tasks/MRs, dependencies between them. Say in one line that
you created it and give the link. For a one-off task with a handful of steps, don't - that's what
the agent task board (`agent-task-board` skill) is for.

Update it whenever the underlying statuses change (something merged, a stage closed), and
whenever the user asks.

## The tools

- `project_board_save(projectScope, content, done, total, inProgress?, unit?, stage?, description?, createdBy?)`
  - creates or **replaces the whole board**. Fields left out are cleared, so pass every field
  each time. `done + inProgress <= total`.
- `project_board_get(projectScope)` - current HTML and numbers. Always read it before updating, so
  you start from the data embedded in the current board instead of rebuilding from memory.
- `project_board_delete(projectScope)` - only when the user confirms.

`projectScope` and `createdBy` are derived the same way as for `memory_save` (git repo name;
`git config user.name`/`user.email`) - never ask.

## The numbers must match the HTML

`done`, `total`, `inProgress` are what the project page shows (total / done / in progress /
remaining). Count **tasks** by default - that's what the user reads there; use another unit (story
points, size units) only when the user asks for it. Compute them from the same data the
HTML renders, in the same unit, and pass them in the same call. `unit` is a short label for that
unit (`tasks`, `pts`, `ед.`); `stage` is a short status (`Stage 1 of 6`, `Cutover`).
`description` is one line on what the board tracks.

## Building the HTML

- One self-contained document: inline CSS and JS, no CDN, no external fonts or images. Keep it
  under ~90 000 characters so it fits one tool call; put detail that doesn't fit on stage pages
  (ordinary `REPORT` entries) and link to them.
- Keep the data separate from the rendering: put it in
  `<script type="application/json" id="board-data">…</script>` and render with plain JS in the
  browser (KPIs, progress per stage, burn-up, "what to do now", dependency graph). Updating then
  means editing the data block, not rewriting the page. In that JSON escape only `</` as `<\/` -
  never write `\uXXXX` literals, tool input unescapes them and the stored page changes.
- Show the date of the data (`данные от YYYY-MM-DD`) on the board itself.
- Theme: the dashboard stamps `data-theme="dark"` or `"light"` on `<html>`. Define colors as CSS
  variables on `:root` and override them under `:root[data-theme="dark"]`, with
  `prefers-color-scheme` as the fallback when the attribute is absent.
- It renders in a sandboxed iframe (scripts allowed, no same-origin): no `fetch` to the dashboard
  API, no `localStorage` you rely on. Links to other dashboard pages need `target="_top"` and an
  absolute path such as `/p/{project}/e/{entry-name}/report`.
- Write the user-facing text in the user's language.

## Never

- Never `memory_save(type: "REPORT")` a board, and never write it to a local file - build it in
  your context and pass it straight to `project_board_save`.
- Never invent progress: if you don't know a status, say so on the board and leave it out of
  `done`.
