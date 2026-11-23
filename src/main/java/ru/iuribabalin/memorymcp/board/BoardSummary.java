package ru.iuribabalin.memorymcp.board;

import java.time.Instant;

/**
 * A board's headline numbers - what the project page and project card show. {@code currentStage}
 * is the title of the first stage with unfinished tasks (null when all are done or there are no
 * stages).
 */
public record BoardSummary(String title, int totalTasks, int doneTasks, int inProgressTasks, int waitingTasks,
                           int readyTasks, int blockedTasks, int totalPoints, int donePoints,
                           String currentStage, Instant updatedAt) {
}
