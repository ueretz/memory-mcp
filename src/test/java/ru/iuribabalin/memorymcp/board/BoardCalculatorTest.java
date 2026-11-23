package ru.iuribabalin.memorymcp.board;

import org.junit.jupiter.api.Test;
import ru.iuribabalin.memorymcp.board.BoardDocument.Group;
import ru.iuribabalin.memorymcp.board.BoardDocument.Size;
import ru.iuribabalin.memorymcp.board.BoardDocument.Stage;
import ru.iuribabalin.memorymcp.board.BoardDocument.Status;
import ru.iuribabalin.memorymcp.board.BoardDocument.Task;
import ru.iuribabalin.memorymcp.board.BoardView.State;
import ru.iuribabalin.memorymcp.board.BoardView.TaskView;
import ru.iuribabalin.memorymcp.service.ProjectBoardInvalidException;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BoardCalculatorTest {

    private static Task task(String key, String group, Status status, String... deps) {
        return new Task(key, "Task " + key, null, group, null, Size.M, status, List.of(deps), null, null, null);
    }

    private static final List<Stage> STAGES = List.of(new Stage("s0", "Platform", null), new Stage("s1", "Product", null));
    private static final List<Group> GROUPS = List.of(
            new Group("core", "Core", null, "s0"), new Group("users", "Users", null, "s1"));

    private static Map<String, TaskView> byKey(BoardCalculator calculator) {
        return calculator.taskViews().stream().collect(Collectors.toMap(TaskView::key, Function.identity()));
    }

    @Test
    void derivesReadyAndBlockedFromDependencies() {
        BoardCalculator calculator = BoardCalculator.of(new BoardDocument(STAGES, GROUPS, List.of(
                task("a", "core", Status.DONE),
                task("b", "core", Status.TODO, "a"),
                task("c", "users", Status.TODO, "core"),
                task("d", "users", Status.WAITING)), null));

        Map<String, TaskView> tasks = byKey(calculator);
        assertThat(tasks.get("a").state()).isEqualTo(State.DONE);
        assertThat(tasks.get("b").state()).isEqualTo(State.READY);
        assertThat(tasks.get("c").state()).isEqualTo(State.BLOCKED);
        assertThat(tasks.get("c").dependsOn()).containsExactly("a", "b");
        assertThat(tasks.get("c").stage()).isEqualTo("s1");
        assertThat(tasks.get("d").state()).isEqualTo(State.WAITING);
        assertThat(tasks.get("b").blocking()).containsExactly("c");
        assertThat(tasks.get("b").unblocks()).isEqualTo(1);
        assertThat(tasks.get("b").points()).isEqualTo(2);

        BoardSummary summary = calculator.summary("t", null);
        assertThat(summary.totalTasks()).isEqualTo(4);
        assertThat(summary.doneTasks()).isEqualTo(1);
        assertThat(summary.readyTasks()).isEqualTo(1);
        assertThat(summary.blockedTasks()).isEqualTo(1);
        assertThat(summary.waitingTasks()).isEqualTo(1);
        assertThat(summary.currentStage()).isEqualTo("Platform");

        BoardView.GroupView users = calculator.groupViews().get(1);
        assertThat(users.dependsOnGroups()).containsExactly("core");
        assertThat(users.state()).isEqualTo(State.WAITING);
    }

    @Test
    void aGroupDependencySkipsTasksOfALaterStage() {
        BoardCalculator calculator = BoardCalculator.of(new BoardDocument(STAGES, GROUPS, List.of(
                task("early", "core", Status.TODO),
                new Task("late", "Late core task", null, "core", "s1", null, Status.TODO, List.of(), null, null, null),
                task("x", "core", Status.TODO, "core")), null));

        assertThat(byKey(calculator).get("x").dependsOn()).containsExactly("early");
    }

    @Test
    void rejectsCyclesAndUnknownReferences() {
        assertThatThrownBy(() -> BoardCalculator.of(new BoardDocument(STAGES, GROUPS, List.of(
                task("a", "core", Status.TODO, "b"), task("b", "core", Status.TODO, "a")), null)))
                .isInstanceOf(ProjectBoardInvalidException.class).hasMessageContaining("cycle");
        assertThatThrownBy(() -> BoardCalculator.of(new BoardDocument(STAGES, GROUPS, List.of(
                task("a", "nope", Status.TODO, "ghost")), null)))
                .isInstanceOf(ProjectBoardInvalidException.class)
                .hasMessageContaining("unknown group 'nope'");
        assertThatThrownBy(() -> BoardCalculator.of(new BoardDocument(STAGES, GROUPS, List.of(
                task("a", "core", Status.TODO, "ghost")), null)))
                .hasMessageContaining("unknown task or group 'ghost'");
        assertThatThrownBy(() -> BoardCalculator.of(new BoardDocument(STAGES, GROUPS, List.of(
                task("a", "core", Status.TODO), task("a", "core", Status.TODO)), null)))
                .hasMessageContaining("duplicate task key 'a'");
    }
}
