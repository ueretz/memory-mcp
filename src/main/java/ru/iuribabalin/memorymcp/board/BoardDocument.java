package ru.iuribabalin.memorymcp.board;

import java.time.Instant;
import java.util.List;

/** What a project board stores: the agent-supplied structure plus the history the server records. */
public record BoardDocument(List<Stage> stages, List<Group> groups, List<Task> tasks, List<HistoryPoint> history) {

    public BoardDocument {
        stages = stages == null ? List.of() : List.copyOf(stages);
        groups = groups == null ? List.of() : List.copyOf(groups);
        tasks = tasks == null ? List.of() : List.copyOf(tasks);
        history = history == null ? List.of() : List.copyOf(history);
    }

    /** An ordered phase of the work (e.g. "Platform", "Cutover"). */
    public record Stage(String key, String title, String description) {
    }

    /** A workstream/block of related tasks (a module, a service), optionally pinned to a stage. */
    public record Group(String key, String title, String description, String stage) {
    }

    /**
     * One unit of work. {@code dependsOn} holds task keys or group keys - a group key means "the
     * group's tasks". {@code stage} defaults to the group's stage. {@code doneAt} is stamped by the
     * server when the task becomes DONE unless the agent supplies it.
     */
    public record Task(String key, String title, String description, String group, String stage, Size size,
                       Status status, List<String> dependsOn, String link, String note, Instant doneAt) {

        public Task {
            dependsOn = dependsOn == null ? List.of() : List.copyOf(dependsOn);
        }

        public Task withStatus(Status newStatus, Instant newDoneAt) {
            return new Task(key, title, description, group, stage, size, newStatus, dependsOn, link, note, newDoneAt);
        }
    }

    /** Snapshot of progress, appended whenever done/total changes. */
    public record HistoryPoint(Instant at, int doneTasks, int totalTasks, int donePoints, int totalPoints, String note) {
    }

    /** What the agent sets. READY/BLOCKED are never set - the server derives them for TODO tasks. */
    public enum Status {
        TODO, IN_PROGRESS, WAITING, DONE
    }

    /** Relative size; weights 1/2/4/8 points. A task without a size counts as S. */
    public enum Size {
        S(1), M(2), L(4), XL(8);

        private final int points;

        Size(int points) {
            this.points = points;
        }

        public int points() {
            return points;
        }
    }
}
