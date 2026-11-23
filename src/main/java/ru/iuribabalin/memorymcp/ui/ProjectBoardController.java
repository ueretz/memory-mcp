package ru.iuribabalin.memorymcp.ui;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import ru.iuribabalin.memorymcp.dto.ProjectBoardDetail;
import ru.iuribabalin.memorymcp.service.ProjectBoardNotFoundException;
import ru.iuribabalin.memorymcp.service.ProjectBoardService;

import java.nio.charset.StandardCharsets;

@RestController
public class ProjectBoardController {

    private final ProjectBoardService boardService;

    public ProjectBoardController(ProjectBoardService boardService) {
        this.boardService = boardService;
    }

    @GetMapping("/api/projects/{projectScope}/board")
    public ProjectBoardDetail get(@PathVariable String projectScope) {
        return boardService.get(projectScope);
    }

    @GetMapping("/api/projects/{projectScope}/board/html")
    public ResponseEntity<byte[]> html(@PathVariable String projectScope) {
        ProjectBoardDetail board = boardService.get(projectScope);
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(projectScope + "-board.html", StandardCharsets.UTF_8).build().toString())
                .body(board.content().getBytes(StandardCharsets.UTF_8));
    }

    @DeleteMapping("/api/projects/{projectScope}/board")
    public ResponseEntity<Void> delete(@PathVariable String projectScope) {
        if (!boardService.delete(projectScope)) {
            throw new ProjectBoardNotFoundException(projectScope);
        }
        return ResponseEntity.noContent().build();
    }
}
