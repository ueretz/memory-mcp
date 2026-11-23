package ru.iuribabalin.memorymcp.mcp;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;
import ru.iuribabalin.memorymcp.board.BoardDocument;
import ru.iuribabalin.memorymcp.board.BoardSummary;
import ru.iuribabalin.memorymcp.board.BoardView;
import ru.iuribabalin.memorymcp.entity.UsageEvent;
import ru.iuribabalin.memorymcp.service.ProjectBoardService;
import ru.iuribabalin.memorymcp.service.UsageEventRecorder;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class ProjectBoardMcpTools {

    private static final String BOARD_SHAPE = "JSON object {stages, groups, tasks, history?}. "
            + "stages: ordered [{key, title, description?}] - phases of the work. "
            + "groups: [{key, title, description?, stage?}] - workstreams/blocks/modules, optionally pinned to a stage. "
            + "tasks: [{key, title, description?, group?, stage? (defaults to the group's), size? (S|M|L|XL = 1/2/4/8 points, default S), "
            + "status (TODO|IN_PROGRESS|WAITING|DONE; WAITING = needs a decision from the user), dependsOn? [task keys or group keys - "
            + "a group key means that group's tasks of the same or an earlier stage], link? (MR/issue URL or ref), note?, doneAt? (ISO instant)}]. "
            + "Never set READY/BLOCKED - the dashboard derives them from dependencies. "
            + "history? [{at, doneTasks, totalTasks, donePoints, totalPoints, note?}] only to import a past; normally omit it - "
            + "the server records a point on every change.";

    private final ProjectBoardService boardService;
    private final UsageEventRecorder usageEventRecorder;

    public ProjectBoardMcpTools(ProjectBoardService boardService, UsageEventRecorder usageEventRecorder) {
        this.boardService = boardService;
        this.usageEventRecorder = usageEventRecorder;
    }

    @McpTool(name = "project_board_set",
            description = "Create or replace the project's board: stages, groups (workstreams) and tasks with statuses and " +
                    "dependencies. The dashboard renders it itself (progress, what can start now, dependency graph, " +
                    "burn-up) on the project page - you supply data, never HTML. Use it when a project has a lot of " +
                    "tracked work (see the project-board skill). Replaces the whole structure; history and doneAt of " +
                    "tasks already DONE are kept. For everyday status changes use project_board_task_update instead.")
    public Map<String, Object> projectBoardSet(
            @McpToolParam(description = "Project this board belongs to, auto-derived from the git repo name", required = true) String projectScope,
            @McpToolParam(description = "Board title, e.g. 'Lumo migration to Java'", required = true) String title,
            @McpToolParam(description = BOARD_SHAPE, required = true) String board,
            @McpToolParam(description = "One or two sentences on what the board tracks", required = false) String description,
            @McpToolParam(description = "Who saved it, e.g. 'Name <email>' - auto-derive from git config, never ask the user", required = false) String createdBy) {
        BoardDocument document = boardService.parseDocument(board);
        BoardView view = boardService.set(projectScope, title, description, document, createdBy);
        usageEventRecorder.record(UsageEvent.Action.PROJECT_BOARD_SAVE, null, projectScope, null, createdBy);
        return result(view);
    }

    @McpTool(name = "project_board_tasks_upsert",
            description = "Add tasks to the project's board or replace existing ones by key (whole task objects); other " +
                    "tasks are untouched. Use it when new work appears or a task's scope/dependencies change.")
    public Map<String, Object> projectBoardTasksUpsert(
            @McpToolParam(description = "Project whose board to change", required = true) String projectScope,
            @McpToolParam(description = "JSON array of task objects, same shape as in project_board_set", required = true) String tasks,
            @McpToolParam(description = "Optional note recorded with the progress point, e.g. the MR that caused it", required = false) String note) {
        BoardView view = boardService.upsertTasks(projectScope, boardService.parseTasks(tasks), note);
        usageEventRecorder.record(UsageEvent.Action.PROJECT_BOARD_SAVE, null, projectScope, null, null);
        return result(view);
    }

    @McpTool(name = "project_board_task_update",
            description = "Change one task's status on the project's board (and optionally its note or link) - the " +
                    "everyday update: started -> IN_PROGRESS, merged -> DONE, needs the user's decision -> WAITING. " +
                    "Returns what became ready to start.")
    public Map<String, Object> projectBoardTaskUpdate(
            @McpToolParam(description = "Project whose board to change", required = true) String projectScope,
            @McpToolParam(description = "Task key", required = true) String taskKey,
            @McpToolParam(description = "TODO, IN_PROGRESS, WAITING or DONE; omit to keep", required = false) BoardDocument.Status status,
            @McpToolParam(description = "New note; empty string clears it, omit to keep", required = false) String note,
            @McpToolParam(description = "New link (MR/issue); empty string clears it, omit to keep", required = false) String link) {
        BoardView view = boardService.updateTask(projectScope, taskKey, status, note, link);
        usageEventRecorder.record(UsageEvent.Action.PROJECT_BOARD_SAVE, null, projectScope, null, null);
        Map<String, Object> result = result(view);
        view.tasks().stream().filter(task -> task.key().equals(taskKey)).findFirst()
                .ifPresent(task -> result.put("task", task));
        return result;
    }

    @McpTool(name = "project_board_get",
            description = "Fetch the project's board with everything derived: each task's state (DONE, IN_PROGRESS, " +
                    "WAITING, READY, BLOCKED), resolved dependencies, what it blocks, group rollups, summary and history.")
    public BoardView projectBoardGet(
            @McpToolParam(description = "Project whose board to fetch", required = true) String projectScope) {
        BoardView result = boardService.get(projectScope);
        usageEventRecorder.record(UsageEvent.Action.PROJECT_BOARD_GET, null, projectScope, null, null);
        return result;
    }

    @McpTool(name = "project_board_delete",
            description = "Delete the project's board. Ask the user to confirm first.")
    public Map<String, Object> projectBoardDelete(
            @McpToolParam(description = "Project whose board to delete", required = true) String projectScope) {
        boolean deleted = boardService.delete(projectScope);
        usageEventRecorder.record(UsageEvent.Action.PROJECT_BOARD_DELETE, null, projectScope, null, null);
        return Map.of("deleted", deleted, "projectScope", projectScope);
    }

    /** Summary plus what can start now - enough to report back without echoing the whole board. */
    private static Map<String, Object> result(BoardView view) {
        Map<String, Object> result = new LinkedHashMap<>();
        BoardSummary summary = view.summary();
        result.put("projectScope", view.projectScope());
        result.put("summary", summary);
        result.put("readyToStart", view.tasks().stream()
                .filter(task -> task.state() == BoardView.State.READY).map(BoardView.TaskView::key).limit(30).toList());
        result.put("waitingForUser", view.tasks().stream()
                .filter(task -> task.state() == BoardView.State.WAITING).map(BoardView.TaskView::key).toList());
        return result;
    }
}
