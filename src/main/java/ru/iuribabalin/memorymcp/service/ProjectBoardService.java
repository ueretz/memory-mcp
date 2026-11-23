package ru.iuribabalin.memorymcp.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.iuribabalin.memorymcp.board.BoardCalculator;
import ru.iuribabalin.memorymcp.board.BoardDocument;
import ru.iuribabalin.memorymcp.board.BoardDocument.HistoryPoint;
import ru.iuribabalin.memorymcp.board.BoardDocument.Status;
import ru.iuribabalin.memorymcp.board.BoardDocument.Task;
import ru.iuribabalin.memorymcp.board.BoardSummary;
import ru.iuribabalin.memorymcp.board.BoardView;
import ru.iuribabalin.memorymcp.entity.ProjectBoard;
import ru.iuribabalin.memorymcp.repository.ProjectBoardRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Project boards: the agent fills in stages, groups and tasks; the server keeps the history and
 * derives states, dependencies and progress; the dashboard renders it.
 */
@Service
public class ProjectBoardService {

    private static final TypeReference<List<Task>> TASK_LIST = new TypeReference<>() {
    };

    private final ProjectBoardRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ProjectBoardService(ProjectBoardRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = Clock.systemUTC();
    }

    /**
     * Creates or replaces the whole board structure. The stored history is kept (or replaced, when
     * {@code document.history()} is non-empty - for importing a board with its past), and a task
     * that was already DONE keeps its {@code doneAt}.
     */
    @Transactional
    public BoardView set(String projectScope, String title, String description, BoardDocument document, String createdBy) {
        requireScope(projectScope);
        Instant now = clock.instant();
        ProjectBoard board = repository.findById(projectScope).orElseGet(() -> {
            ProjectBoard created = new ProjectBoard();
            created.setProjectScope(projectScope);
            created.setCreatedAt(now);
            return created;
        });
        BoardDocument previous = board.getData() == null ? new BoardDocument(null, null, null, null) : read(board);
        List<HistoryPoint> history = document.history().isEmpty() ? previous.history() : document.history();
        BoardDocument next = new BoardDocument(document.stages(), document.groups(),
                stampDoneAt(document.tasks(), previous.tasks(), now), history);

        board.setTitle(blank(title) ? (blank(board.getTitle()) ? projectScope : board.getTitle()) : title);
        board.setDescription(blank(description) ? null : description);
        if (!blank(createdBy)) {
            board.setCreatedBy(createdBy);
        }
        return store(board, next, now, null);
    }

    /** Adds tasks or replaces existing ones by key; every other task stays as it is. */
    @Transactional
    public BoardView upsertTasks(String projectScope, List<Task> incoming, String note) {
        ProjectBoard board = load(projectScope);
        BoardDocument previous = read(board);
        Map<String, Task> merged = new LinkedHashMap<>();
        previous.tasks().forEach(task -> merged.put(task.key(), task));
        for (Task task : incoming) {
            if (task == null || blank(task.key())) {
                throw new ProjectBoardInvalidException("every task needs a key");
            }
            merged.put(task.key(), task);
        }
        Instant now = clock.instant();
        BoardDocument next = new BoardDocument(previous.stages(), previous.groups(),
                stampDoneAt(new ArrayList<>(merged.values()), previous.tasks(), now), previous.history());
        return store(board, next, now, note);
    }

    /** The everyday update: change one task's status (and optionally its note or link). */
    @Transactional
    public BoardView updateTask(String projectScope, String taskKey, Status status, String note, String link) {
        ProjectBoard board = load(projectScope);
        BoardDocument previous = read(board);
        boolean found = false;
        List<Task> tasks = new ArrayList<>();
        for (Task task : previous.tasks()) {
            if (task.key().equals(taskKey)) {
                found = true;
                task = new Task(task.key(), task.title(), task.description(), task.group(), task.stage(), task.size(),
                        status == null ? task.status() : status, task.dependsOn(),
                        link == null ? task.link() : blankToNull(link), note == null ? task.note() : blankToNull(note),
                        task.doneAt());
            }
            tasks.add(task);
        }
        if (!found) {
            throw new ProjectBoardInvalidException("no task '" + taskKey + "' on the board of '" + projectScope + "'");
        }
        Instant now = clock.instant();
        BoardDocument next = new BoardDocument(previous.stages(), previous.groups(),
                stampDoneAt(tasks, previous.tasks(), now), previous.history());
        return store(board, next, now, status == Status.DONE ? taskKey : null);
    }

    @Transactional(readOnly = true)
    public BoardView get(String projectScope) {
        ProjectBoard board = load(projectScope);
        return view(board, read(board));
    }

    /** Headline numbers of every board, keyed by project scope. */
    @Transactional(readOnly = true)
    public Map<String, BoardSummary> summaries() {
        Map<String, BoardSummary> summaries = new HashMap<>();
        for (ProjectBoard board : repository.findAll()) {
            summaries.put(board.getProjectScope(),
                    BoardCalculator.of(read(board)).summary(board.getTitle(), board.getUpdatedAt()));
        }
        return summaries;
    }

    /** Returns false when the project had no board. */
    @Transactional
    public boolean delete(String projectScope) {
        if (!repository.existsById(projectScope)) {
            return false;
        }
        repository.deleteById(projectScope);
        return true;
    }

    /** Parses the agent's JSON for a task list, turning malformed input into a readable error. */
    public List<Task> parseTasks(String json) {
        try {
            List<Task> tasks = objectMapper.readValue(json, TASK_LIST);
            return tasks == null ? List.of() : tasks;
        } catch (JacksonException e) {
            throw new ProjectBoardInvalidException("tasks is not a valid JSON array of tasks: " + e.getOriginalMessage());
        }
    }

    public BoardDocument parseDocument(String json) {
        try {
            BoardDocument document = objectMapper.readValue(json, BoardDocument.class);
            if (document == null) {
                throw new ProjectBoardInvalidException("board is empty");
            }
            return document;
        } catch (JacksonException e) {
            throw new ProjectBoardInvalidException("board is not valid JSON: " + e.getOriginalMessage());
        }
    }

    private BoardView store(ProjectBoard board, BoardDocument document, Instant now, String note) {
        BoardCalculator calculator = BoardCalculator.of(document);
        BoardSummary summary = calculator.summary(board.getTitle(), now);
        List<HistoryPoint> history = new ArrayList<>(document.history());
        HistoryPoint last = history.isEmpty() ? null : history.getLast();
        if (last == null || last.doneTasks() != summary.doneTasks() || last.totalTasks() != summary.totalTasks()
                || last.donePoints() != summary.donePoints() || last.totalPoints() != summary.totalPoints()) {
            history.add(new HistoryPoint(now, summary.doneTasks(), summary.totalTasks(), summary.donePoints(),
                    summary.totalPoints(), note));
        }
        BoardDocument stored = new BoardDocument(document.stages(), document.groups(), document.tasks(), history);
        board.setData(objectMapper.writeValueAsString(stored));
        board.setUpdatedAt(now);
        return view(repository.save(board), stored);
    }

    private BoardView view(ProjectBoard board, BoardDocument document) {
        BoardCalculator calculator = BoardCalculator.of(document);
        return new BoardView(board.getProjectScope(), board.getTitle(), board.getDescription(), document.stages(),
                calculator.groupViews(), calculator.taskViews(), document.history(),
                calculator.summary(board.getTitle(), board.getUpdatedAt()),
                board.getCreatedBy(), board.getCreatedAt(), board.getUpdatedAt());
    }

    /**
     * DONE tasks get a {@code doneAt}: the one supplied, else the one they already had, else now.
     * Anything not DONE has none. A missing status means TODO.
     */
    private static List<Task> stampDoneAt(List<Task> tasks, List<Task> previous, Instant now) {
        Map<String, Task> before = new HashMap<>();
        previous.forEach(task -> before.put(task.key(), task));
        List<Task> stamped = new ArrayList<>();
        for (Task task : tasks) {
            if (task == null) {
                throw new ProjectBoardInvalidException("tasks must not contain null");
            }
            Status status = BoardCalculator.status(task);
            Instant doneAt = null;
            if (status == Status.DONE) {
                Task old = before.get(task.key());
                doneAt = task.doneAt() != null ? task.doneAt()
                        : old != null && old.status() == Status.DONE && old.doneAt() != null ? old.doneAt() : now;
            }
            stamped.add(task.withStatus(status, doneAt));
        }
        return stamped;
    }

    private ProjectBoard load(String projectScope) {
        return repository.findById(projectScope).orElseThrow(() -> new ProjectBoardNotFoundException(projectScope));
    }

    private BoardDocument read(ProjectBoard board) {
        return objectMapper.readValue(board.getData(), BoardDocument.class);
    }

    private static void requireScope(String projectScope) {
        if (blank(projectScope)) {
            throw new ProjectBoardInvalidException("projectScope is required");
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return blank(value) ? null : value;
    }
}
