package ru.iuribabalin.memorymcp.dto;

import ru.iuribabalin.memorymcp.board.BoardSummary;

/** {@code board} is null when the project has no board. */
public record ProjectSummary(String projectScope, long commonEntryCount, long taskCount, BoardSummary board) {
}
