package ru.iuribabalin.memorymcp.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import ru.iuribabalin.memorymcp.dto.BoardProgress;
import ru.iuribabalin.memorymcp.dto.ProjectBoardDetail;
import ru.iuribabalin.memorymcp.dto.ProjectSummary;
import ru.iuribabalin.memorymcp.dto.SaveProjectBoardRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class ProjectBoardServiceTest {

    private static final String SCOPE = "board-svc-test-project";

    @Autowired
    private ProjectBoardService boardService;

    @Autowired
    private ProjectService projectService;

    private static SaveProjectBoardRequest request(String content, Integer done, Integer total, Integer inProgress, String stage) {
        return new SaveProjectBoardRequest(SCOPE, "desc", content, done, total, inProgress, "pts", stage, "Tester <t@example.com>");
    }

    @Test
    void saveCreatesThenReplacesTheWholeBoard() {
        ProjectBoardDetail first = boardService.save(request("<html>v1</html>", 3, 10, 2, "Stage 1"));
        ProjectBoardDetail second = boardService.save(request("<html>v2</html>", 5, 10, null, null));

        ProjectBoardDetail stored = boardService.get(SCOPE);
        assertThat(stored.content()).isEqualTo("<html>v2</html>");
        assertThat(stored.done()).isEqualTo(5);
        assertThat(stored.inProgress()).isNull();
        assertThat(stored.stage()).isNull();
        assertThat(stored.createdAt()).isEqualTo(first.createdAt());
        assertThat(second.updatedAt()).isAfterOrEqualTo(first.updatedAt());
    }

    @Test
    void rejectsProgressThatDoesNotAddUp() {
        assertThatThrownBy(() -> boardService.save(request("<html/>", 8, 10, 3, null)))
                .isInstanceOf(ProjectBoardInvalidException.class).hasMessageContaining("exceeds total");
        assertThatThrownBy(() -> boardService.save(request("<html/>", -1, 10, null, null)))
                .isInstanceOf(ProjectBoardInvalidException.class);
        assertThatThrownBy(() -> boardService.save(request("<html/>", null, 10, null, null)))
                .isInstanceOf(ProjectBoardInvalidException.class);
        assertThatThrownBy(() -> boardService.save(request("  ", 1, 10, null, null)))
                .isInstanceOf(ProjectBoardInvalidException.class);
    }

    @Test
    void getAndDeleteOfAMissingBoard() {
        assertThatThrownBy(() -> boardService.get(SCOPE)).isInstanceOf(ProjectBoardNotFoundException.class);
        assertThat(boardService.delete(SCOPE)).isFalse();
    }

    @Test
    void aProjectWithOnlyABoardIsListedWithItsProgress() {
        boardService.save(request("<html/>", 4, 10, 1, "Stage 2"));

        ProjectSummary summary = projectService.list().stream()
                .filter(p -> p.projectScope().equals(SCOPE)).findFirst().orElseThrow();

        BoardProgress board = summary.board();
        assertThat(board).isNotNull();
        assertThat(board.done()).isEqualTo(4);
        assertThat(board.total()).isEqualTo(10);
        assertThat(board.inProgress()).isEqualTo(1);
        assertThat(board.unit()).isEqualTo("pts");
        assertThat(board.stage()).isEqualTo("Stage 2");
    }

    @Test
    void deletingTheProjectDeletesItsBoard() {
        boardService.save(request("<html/>", 1, 2, null, null));

        projectService.delete(SCOPE);

        assertThat(boardService.find(SCOPE)).isEmpty();
    }
}
