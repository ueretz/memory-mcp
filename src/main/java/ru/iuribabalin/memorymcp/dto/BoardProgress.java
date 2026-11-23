package ru.iuribabalin.memorymcp.dto;

import ru.iuribabalin.memorymcp.entity.ProjectBoard;

import java.time.Instant;

/** A board's progress numbers without its HTML - cheap enough for the project list. */
public record BoardProgress(int done, int total, Integer inProgress, String unit, String stage,
                            String description, Instant updatedAt) {

    public static BoardProgress of(ProjectBoard board) {
        return new BoardProgress(board.getDone(), board.getTotal(), board.getInProgress(), board.getUnit(),
                board.getStage(), board.getDescription(), board.getUpdatedAt());
    }
}
