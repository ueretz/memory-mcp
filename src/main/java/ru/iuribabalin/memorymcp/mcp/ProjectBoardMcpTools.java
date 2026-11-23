package ru.iuribabalin.memorymcp.mcp;

import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;
import ru.iuribabalin.memorymcp.dto.ProjectBoardDetail;
import ru.iuribabalin.memorymcp.dto.SaveProjectBoardRequest;
import ru.iuribabalin.memorymcp.entity.UsageEvent;
import ru.iuribabalin.memorymcp.service.ProjectBoardService;
import ru.iuribabalin.memorymcp.service.UsageEventRecorder;

import java.util.Map;

@Component
public class ProjectBoardMcpTools {

    private final ProjectBoardService boardService;
    private final UsageEventRecorder usageEventRecorder;

    public ProjectBoardMcpTools(ProjectBoardService boardService, UsageEventRecorder usageEventRecorder) {
        this.boardService = boardService;
        this.usageEventRecorder = usageEventRecorder;
    }

    @McpTool(name = "project_board_save",
            description = "Create or replace the project's board - one self-contained HTML dashboard per project " +
                    "(tasks, progress, stages), shown at the top of the project page, plus the progress numbers " +
                    "shown on the project's card in the project list. Use it when a project has a lot of tracked " +
                    "work (a roadmap, stages, dozens of changes) - see the project-board skill. Every call replaces " +
                    "the whole board: HTML and numbers together, so pass the current numbers each time and keep " +
                    "them equal to what the HTML shows. Not a memory entry: it doesn't appear in memory_list/search.")
    public ProjectBoardDetail projectBoardSave(
            @McpToolParam(description = "Project this board belongs to, auto-derived from the git repo name", required = true) String projectScope,
            @McpToolParam(description = "A full self-contained HTML document (inline CSS/JS, no external resources). Rendered in a " +
                    "sandboxed iframe with data-theme=\"dark\"/\"light\" stamped on <html>", required = true) String content,
            @McpToolParam(description = "Work units done", required = true) Integer done,
            @McpToolParam(description = "Total work units; done + inProgress must not exceed it", required = true) Integer total,
            @McpToolParam(description = "Work units in progress", required = false) Integer inProgress,
            @McpToolParam(description = "Short label for the units, e.g. 'tasks', 'pts', 'ед.'", required = false) String unit,
            @McpToolParam(description = "Short current status, e.g. 'Stage 1 of 6'", required = false) String stage,
            @McpToolParam(description = "One-line summary of what the board tracks", required = false) String description,
            @McpToolParam(description = "Who saved it, e.g. 'Name <email>' - auto-derive from git config, never ask the user", required = false) String createdBy) {
        ProjectBoardDetail result = boardService.save(new SaveProjectBoardRequest(
                projectScope, description, content, done, total, inProgress, unit, stage, createdBy));
        usageEventRecorder.record(UsageEvent.Action.PROJECT_BOARD_SAVE, null, projectScope, null, createdBy);
        return withoutContent(result);
    }

    @McpTool(name = "project_board_get",
            description = "Fetch the project's board: its HTML and progress numbers. Use it before updating a board " +
                    "to pull the data embedded in the current HTML.")
    public ProjectBoardDetail projectBoardGet(
            @McpToolParam(description = "Project whose board to fetch", required = true) String projectScope) {
        ProjectBoardDetail result = boardService.get(projectScope);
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

    /** The agent just sent the HTML - echoing ~90 KB back would only burn its context. */
    private static ProjectBoardDetail withoutContent(ProjectBoardDetail board) {
        return new ProjectBoardDetail(board.projectScope(), board.description(), null, board.done(), board.total(),
                board.inProgress(), board.unit(), board.stage(), board.createdBy(), board.createdAt(), board.updatedAt());
    }
}
