package ru.iuribabalin.memorymcp.service;

public class ProjectBoardNotFoundException extends RuntimeException {

    public ProjectBoardNotFoundException(String projectScope) {
        super("Project '" + projectScope + "' has no board - create one with project_board_save");
    }
}
