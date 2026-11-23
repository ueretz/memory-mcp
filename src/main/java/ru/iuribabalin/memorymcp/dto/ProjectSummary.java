package ru.iuribabalin.memorymcp.dto;

/** {@code board} is null when the project has no board. */
public record ProjectSummary(String projectScope, long commonEntryCount, long taskCount, BoardProgress board) {
}
