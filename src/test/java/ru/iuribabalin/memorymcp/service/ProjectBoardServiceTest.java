package ru.iuribabalin.memorymcp.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import ru.iuribabalin.memorymcp.board.BoardDocument;
import ru.iuribabalin.memorymcp.board.BoardDocument.Status;
import ru.iuribabalin.memorymcp.board.BoardSummary;
import ru.iuribabalin.memorymcp.board.BoardView;
import ru.iuribabalin.memorymcp.dto.ProjectSummary;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class ProjectBoardServiceTest {

    private static final String SCOPE = "board-svc-test-project";

    private static final String BOARD = """
            {"stages":[{"key":"s0","title":"Platform"}],
             "groups":[{"key":"core","title":"Core","stage":"s0"}],
             "tasks":[{"key":"a","title":"A","group":"core","size":"L","status":"DONE"},
                      {"key":"b","title":"B","group":"core","status":"TODO","dependsOn":["a"]},
                      {"key":"c","title":"C","group":"core","status":"TODO","dependsOn":["b"]}]}
            """;

    @Autowired
    private ProjectBoardService boardService;

    @Autowired
    private ProjectService projectService;

    private BoardView create() {
        return boardService.set(SCOPE, "Migration", "desc", boardService.parseDocument(BOARD), "Tester <t@example.com>");
    }

    private static BoardView.TaskView task(BoardView view, String key) {
        return view.tasks().stream().filter(t -> t.key().equals(key)).findFirst().orElseThrow();
    }

    @Test
    void setStoresTheStructureStampsDoneAtAndRecordsHistory() {
        BoardView view = create();

        assertThat(view.title()).isEqualTo("Migration");
        assertThat(task(view, "a").doneAt()).isNotNull();
        assertThat(task(view, "b").state()).isEqualTo(BoardView.State.READY);
        assertThat(task(view, "c").state()).isEqualTo(BoardView.State.BLOCKED);
        assertThat(view.summary().donePoints()).isEqualTo(4);
        assertThat(view.summary().totalPoints()).isEqualTo(6);
        assertThat(view.history()).hasSize(1);
        assertThat(view.history().getFirst().doneTasks()).isEqualTo(1);
    }

    @Test
    void updatingATaskUnblocksItsDependentsAndKeepsHistory() {
        BoardView created = create();

        BoardView view = boardService.updateTask(SCOPE, "b", Status.DONE, "merged !7", null);

        assertThat(task(view, "b").doneAt()).isNotNull();
        assertThat(task(view, "b").note()).isEqualTo("merged !7");
        assertThat(task(view, "c").state()).isEqualTo(BoardView.State.READY);
        assertThat(task(view, "a").doneAt()).isEqualTo(task(created, "a").doneAt());
        assertThat(view.history()).hasSize(2);
        assertThat(view.history().getLast().note()).isEqualTo("b");

        BoardView reopened = boardService.updateTask(SCOPE, "b", Status.IN_PROGRESS, null, null);
        assertThat(task(reopened, "b").doneAt()).isNull();
        assertThat(task(reopened, "c").state()).isEqualTo(BoardView.State.BLOCKED);
    }

    @Test
    void upsertAddsAndReplacesTasksByKey() {
        create();

        BoardView view = boardService.upsertTasks(SCOPE, boardService.parseTasks("""
                [{"key":"c","title":"C renamed","group":"core","status":"WAITING","dependsOn":["b"]},
                 {"key":"d","title":"D","group":"core","dependsOn":["core"]}]
                """), null);

        assertThat(view.tasks()).extracting(BoardView.TaskView::key).containsExactly("a", "b", "c", "d");
        assertThat(task(view, "c").title()).isEqualTo("C renamed");
        assertThat(task(view, "c").state()).isEqualTo(BoardView.State.WAITING);
        assertThat(task(view, "d").status()).isEqualTo(Status.TODO);
        assertThat(task(view, "d").dependsOn()).containsExactly("a", "b", "c");
    }

    @Test
    void invalidInputIsRejectedWithoutTouchingTheBoard() {
        create();

        assertThatThrownBy(() -> boardService.upsertTasks(SCOPE, boardService.parseTasks("""
                [{"key":"a","title":"A","group":"core","status":"TODO","dependsOn":["c"]}]
                """), null)).isInstanceOf(ProjectBoardInvalidException.class).hasMessageContaining("cycle");
        assertThatThrownBy(() -> boardService.parseTasks("{not json")).isInstanceOf(ProjectBoardInvalidException.class);
        assertThatThrownBy(() -> boardService.updateTask(SCOPE, "ghost", Status.DONE, null, null))
                .isInstanceOf(ProjectBoardInvalidException.class);

        assertThat(task(boardService.get(SCOPE), "a").state()).isEqualTo(BoardView.State.DONE);
    }

    @Test
    void missingBoard() {
        assertThatThrownBy(() -> boardService.get(SCOPE)).isInstanceOf(ProjectBoardNotFoundException.class);
        assertThat(boardService.delete(SCOPE)).isFalse();
    }

    @Test
    void aProjectWithOnlyABoardIsListedWithItsSummaryAndDeletedWithIt() {
        create();

        ProjectSummary summary = projectService.list().stream()
                .filter(p -> p.projectScope().equals(SCOPE)).findFirst().orElseThrow();
        BoardSummary board = summary.board();
        assertThat(board.totalTasks()).isEqualTo(3);
        assertThat(board.doneTasks()).isEqualTo(1);
        assertThat(board.readyTasks()).isEqualTo(1);
        assertThat(board.currentStage()).isEqualTo("Platform");

        projectService.delete(SCOPE);
        assertThat(boardService.delete(SCOPE)).isFalse();
    }

    @Test
    void setKeepsHistoryAcrossReplacements() {
        create();
        BoardView view = boardService.set(SCOPE, null, null, new BoardDocument(null, null, List.of(), null), null);
        assertThat(view.title()).isEqualTo("Migration");
        assertThat(view.history()).hasSize(2);
        assertThat(view.history().getLast().totalTasks()).isZero();
    }
}
