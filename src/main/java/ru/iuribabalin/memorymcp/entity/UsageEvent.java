package ru.iuribabalin.memorymcp.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "usage_events")
public class UsageEvent {

    public enum Action {
        SAVE, GET, LIST, SEARCH, GRAPH, RELATED, DELETE, TASK_START, TASK_CLOSE, FOLDER_CREATE,
        TASK_SPEC_SET, TASK_CANCEL, AGENT_TASK_SPEC_SET,
        AGENT_TASK_CREATE, AGENT_TASK_UPDATE, AGENT_TASK_DELETE, AGENT_TASK_CLAIM,
        FOLDER_DELETE, TASK_DELETE, PROJECT_DELETE,
        PIPELINE_RUN_START, PIPELINE_RUN_STEP_UPDATE, PIPELINE_RUN_COMPLETE, PIPELINE_RUN_STEP_CHECK,
        PROJECT_BOARD_SAVE, PROJECT_BOARD_GET, PROJECT_BOARD_DELETE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Action action;

    @Column(name = "entry_name", length = 500)
    private String entryName;

    @Column(name = "project_scope", length = 200)
    private String projectScope;

    @Column(name = "task_key", length = 100)
    private String taskKey;

    @Column(name = "created_by", length = 300)
    private String createdBy;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    public Long getId() {
        return id;
    }

    public Action getAction() {
        return action;
    }

    public void setAction(Action action) {
        this.action = action;
    }

    public String getEntryName() {
        return entryName;
    }

    public void setEntryName(String entryName) {
        this.entryName = entryName;
    }

    public String getProjectScope() {
        return projectScope;
    }

    public void setProjectScope(String projectScope) {
        this.projectScope = projectScope;
    }

    public String getTaskKey() {
        return taskKey;
    }

    public void setTaskKey(String taskKey) {
        this.taskKey = taskKey;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }
}
