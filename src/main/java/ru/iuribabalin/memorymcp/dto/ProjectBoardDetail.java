package ru.iuribabalin.memorymcp.dto;

import ru.iuribabalin.memorymcp.entity.ProjectBoard;

import java.time.Instant;

public record ProjectBoardDetail(String projectScope, String description, String content, int done, int total,
                                 Integer inProgress, String unit, String stage, String createdBy,
                                 Instant createdAt, Instant updatedAt) {

    public static ProjectBoardDetail of(ProjectBoard board) {
        return new ProjectBoardDetail(board.getProjectScope(), board.getDescription(), board.getContent(),
                board.getDone(), board.getTotal(), board.getInProgress(), board.getUnit(), board.getStage(),
                board.getCreatedBy(), board.getCreatedAt(), board.getUpdatedAt());
    }
}
