-- A project's board: one self-contained HTML page per project plus the progress numbers the
-- dashboard shows on the project card. Its own table, not a memory entry, so it never lands in the
-- common entries pile, search or the graph. Keyed by project_scope: at most one board per project.
CREATE TABLE project_boards (
    project_scope VARCHAR(200) PRIMARY KEY,
    description   VARCHAR(1000),
    content       TEXT         NOT NULL,
    done          INTEGER      NOT NULL,
    total         INTEGER      NOT NULL,
    in_progress   INTEGER,
    unit          VARCHAR(40),
    stage         VARCHAR(200),
    created_by    VARCHAR(300),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_project_boards_progress CHECK (
        done >= 0 AND total >= 0 AND (in_progress IS NULL OR in_progress >= 0)
        AND done + COALESCE(in_progress, 0) <= total)
);
