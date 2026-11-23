package ru.iuribabalin.memorymcp.ui;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import ru.iuribabalin.memorymcp.board.BoardView;
import ru.iuribabalin.memorymcp.service.ProjectBoardNotFoundException;
import ru.iuribabalin.memorymcp.service.ProjectBoardService;

@RestController
public class ProjectBoardController {

    private final ProjectBoardService boardService;

    public ProjectBoardController(ProjectBoardService boardService) {
        this.boardService = boardService;
    }

    @GetMapping("/api/projects/{projectScope}/board")
    public BoardView get(@PathVariable String projectScope) {
        return boardService.get(projectScope);
    }

    @DeleteMapping("/api/projects/{projectScope}/board")
    public ResponseEntity<Void> delete(@PathVariable String projectScope) {
        if (!boardService.delete(projectScope)) {
            throw new ProjectBoardNotFoundException(projectScope);
        }
        return ResponseEntity.noContent().build();
    }
}
