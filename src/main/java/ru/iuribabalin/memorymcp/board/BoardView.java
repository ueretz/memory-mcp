package ru.iuribabalin.memorymcp.board;

import java.time.Instant;
import java.util.List;

/** A board as the dashboard reads it: the stored structure plus everything derived from it. */
public record BoardView(String projectScope, String title, String description,
                        List<BoardDocument.Stage> stages, List<GroupView> groups, List<TaskView> tasks,
                        List<BoardDocument.HistoryPoint> history, BoardSummary summary,
                        String createdBy, Instant createdAt, Instant updatedAt) {

    /**
     * Derived state of a task: DONE, IN_PROGRESS and WAITING come from its status; a TODO task is
     * READY when everything it depends on is DONE, BLOCKED otherwise.
     */
    public enum State {
        DONE, IN_PROGRESS, WAITING, READY, BLOCKED
    }

    /**
     * {@code dependsOn} is the resolved list of task keys (group references expanded);
     * {@code blocking} the tasks that wait on this one; {@code unblocks} how many tasks become READY
     * once this one is DONE.
     */
    public record TaskView(String key, String title, String description, String group, String stage,
                           BoardDocument.Size size, int points, BoardDocument.Status status, State state,
                           List<String> dependsOn, List<String> blocking, int unblocks,
                           String link, String note, Instant doneAt) {
    }

    /** A group with its derived state (worst-first over its tasks) and the groups it depends on. */
    public record GroupView(String key, String title, String description, String stage, State state,
                            List<String> dependsOnGroups, StateCounts counts) {
    }

    public record StateCounts(int total, int done, int inProgress, int waiting, int ready, int blocked,
                              int totalPoints, int donePoints) {
    }
}
