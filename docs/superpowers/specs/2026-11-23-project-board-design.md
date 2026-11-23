# Project board — design

## Intent

A project with a lot of work needs one place that shows where it stands: tasks, progress, stages.
Until now that was a REPORT memory entry (`lumo-board`): it sat in the pile of common entries and was
reached as "entry → report", and the project list showed nothing about it. The board becomes its own
entity — the project's board — shown on the project page, with its progress on the project card.

The agent creates the board itself when a project has a lot of tasks (roadmap, stages, many changes);
the user doesn't create it by hand.

The second ask: the common entries pile on the project page keeps growing. Common becomes a
folder-like card that leads to its own page.

## Goals

- At most one board per project, stored in its own table, not a memory entry.
- The agent saves it with `project_board_save` (upsert: HTML + progress numbers), reads it with
  `project_board_get`, removes it with `project_board_delete`.
- Progress is structured: `done`, `total`, optional `inProgress`, `unit`, `stage`. The HTML is opaque
  to the dashboard, so the numbers are passed explicitly and overwritten together with the HTML.
- Project list: a card with a board shows a progress bar and `done / total unit · N% · stage`.
- Project page: the board at the top (progress strip, "updated …", full screen, download HTML),
  rendered in a sandboxed iframe with the dashboard theme stamped in, like reports.
- Full-screen board page: `/p/:project/board`.
- Common: a card in the Folders row; `/p/:project/common` lists the common entries with type filters.
- A `project-board` skill tells the agent when and how to build a board.

## Non-goals

- No board history/versions. No several boards per project.
- The dashboard does not compute progress from memory-mcp tasks: board data comes from wherever the
  project tracks work (OpenSpec, MRs, ...), the agent supplies it.
- Stage sub-pages stay ordinary REPORT entries the board links to.

## Anti-goals

- The board must not show up as one more entry in the common pile, in search or in the graph.
- Progress shown on the card must never disagree with the board it came from — numbers and HTML are
  written in one call.

## Approaches

- **A. Pin an existing REPORT entry as the project's board.** Cheapest, `lumo-board` works as is, but
  the board stays an entry in the pile, and the agent needs two steps (save, then pin).
- **B. Board as its own entity (picked).** Own table, own MCP tools and API. The user asked for the
  board to be a separate entity; the agent creates it, so one dedicated tool is simpler for it.
- **C. Native Vue board computed from memory-mcp tasks.** Rejected: real boards (Lumo) track work that
  isn't memory-mcp tasks.

## Design

- Migration `V26__add_project_boards.sql`: `project_boards(project_scope PK, description, content,
  done, total, in_progress, unit, stage, created_by, created_at, updated_at)` with checks
  `0 <= done`, `done + coalesce(in_progress,0) <= total`.
- A project with only a board still counts as a project (scope union includes `project_boards`);
  `project_delete` deletes the board too.
- `ProjectSummary` gains a nullable `board` (progress only, no HTML).
- REST: `GET /api/projects/{scope}/board` (404 if none), `GET .../board/html` (download),
  `DELETE .../board`.
- Iframe sandbox for boards: `allow-scripts allow-popups allow-top-navigation-by-user-activation`, so
  links with `target="_top"` to stage pages work.
- Existing `lumo-board` is moved once by the agent with `project_board_save`; not migrated in SQL.

## Builder's calls

- Validation messages, card/strip visuals, empty states, skill wording.
