package ru.iuribabalin.memorymcp.dto;

public record SaveProjectBoardRequest(String projectScope, String description, String content, Integer done,
                                      Integer total, Integer inProgress, String unit, String stage,
                                      String createdBy) {
}
