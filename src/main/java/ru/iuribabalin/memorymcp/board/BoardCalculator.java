package ru.iuribabalin.memorymcp.board;

import ru.iuribabalin.memorymcp.board.BoardDocument.Group;
import ru.iuribabalin.memorymcp.board.BoardDocument.Stage;
import ru.iuribabalin.memorymcp.board.BoardDocument.Status;
import ru.iuribabalin.memorymcp.board.BoardDocument.Task;
import ru.iuribabalin.memorymcp.board.BoardView.GroupView;
import ru.iuribabalin.memorymcp.board.BoardView.State;
import ru.iuribabalin.memorymcp.board.BoardView.StateCounts;
import ru.iuribabalin.memorymcp.board.BoardView.TaskView;
import ru.iuribabalin.memorymcp.service.ProjectBoardInvalidException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates a board and derives everything the dashboard shows from it: resolved dependencies,
 * per-task state, per-group rollups and the headline summary. Pure - no I/O, no clock.
 */
public final class BoardCalculator {

    private final BoardDocument document;
    private final Map<String, Stage> stages = new LinkedHashMap<>();
    private final Map<String, Integer> stageOrder = new HashMap<>();
    private final Map<String, Group> groups = new LinkedHashMap<>();
    private final Map<String, Task> tasks = new LinkedHashMap<>();
    private final Map<String, List<String>> resolvedDeps = new LinkedHashMap<>();
    private final Map<String, State> states = new HashMap<>();

    private BoardCalculator(BoardDocument document) {
        this.document = document;
    }

    /** Validates the document; throws {@link ProjectBoardInvalidException} naming every problem found. */
    public static BoardCalculator of(BoardDocument document) {
        BoardCalculator calculator = new BoardCalculator(document);
        calculator.index();
        calculator.resolveDependencies();
        calculator.computeStates();
        return calculator;
    }

    public static int points(Task task) {
        return task.size() == null ? 1 : task.size().points();
    }

    public static Status status(Task task) {
        return task.status() == null ? Status.TODO : task.status();
    }

    /** Stage of a task: its own, else its group's; null when neither is set. */
    public String stageOf(Task task) {
        if (task.stage() != null) {
            return task.stage();
        }
        Group group = task.group() == null ? null : groups.get(task.group());
        return group == null ? null : group.stage();
    }

    private void index() {
        List<String> problems = new ArrayList<>();
        int order = 0;
        for (Stage stage : document.stages()) {
            if (blank(stage.key()) || blank(stage.title())) {
                problems.add("every stage needs a key and a title");
            } else if (stages.putIfAbsent(stage.key(), stage) != null) {
                problems.add("duplicate stage key '" + stage.key() + "'");
            } else {
                stageOrder.put(stage.key(), order++);
            }
        }
        for (Group group : document.groups()) {
            if (blank(group.key()) || blank(group.title())) {
                problems.add("every group needs a key and a title");
            } else if (groups.putIfAbsent(group.key(), group) != null) {
                problems.add("duplicate group key '" + group.key() + "'");
            } else if (group.stage() != null && !stages.containsKey(group.stage())) {
                problems.add("group '" + group.key() + "' refers to unknown stage '" + group.stage() + "'");
            }
        }
        for (Task task : document.tasks()) {
            if (blank(task.key()) || blank(task.title())) {
                problems.add("every task needs a key and a title");
                continue;
            }
            if (tasks.putIfAbsent(task.key(), task) != null) {
                problems.add("duplicate task key '" + task.key() + "'");
            }
            if (groups.containsKey(task.key())) {
                problems.add("task key '" + task.key() + "' is also a group key - dependencies would be ambiguous");
            }
            if (task.group() != null && !groups.containsKey(task.group())) {
                problems.add("task '" + task.key() + "' refers to unknown group '" + task.group() + "'");
            }
            if (task.stage() != null && !stages.containsKey(task.stage())) {
                problems.add("task '" + task.key() + "' refers to unknown stage '" + task.stage() + "'");
            }
        }
        fail(problems);
    }

    /**
     * A task key stays as is; a group key expands to that group's tasks, minus the task itself and
     * minus tasks of a later stage than the dependent task (a stage can't wait on a later one).
     */
    private void resolveDependencies() {
        List<String> problems = new ArrayList<>();
        Map<String, List<Task>> byGroup = new HashMap<>();
        tasks.values().forEach(task -> {
            if (task.group() != null) {
                byGroup.computeIfAbsent(task.group(), key -> new ArrayList<>()).add(task);
            }
        });
        for (Task task : tasks.values()) {
            Set<String> resolved = new LinkedHashSet<>();
            Integer ownStage = stageIndex(task);
            for (String ref : task.dependsOn()) {
                if (ref == null || ref.equals(task.key())) {
                    problems.add("task '" + task.key() + "' depends on itself");
                } else if (tasks.containsKey(ref)) {
                    resolved.add(ref);
                } else if (groups.containsKey(ref)) {
                    for (Task member : byGroup.getOrDefault(ref, List.of())) {
                        Integer memberStage = stageIndex(member);
                        boolean later = ownStage != null && memberStage != null && memberStage > ownStage;
                        if (!member.key().equals(task.key()) && !later) {
                            resolved.add(member.key());
                        }
                    }
                } else {
                    problems.add("task '" + task.key() + "' depends on unknown task or group '" + ref + "'");
                }
            }
            resolvedDeps.put(task.key(), List.copyOf(resolved));
        }
        fail(problems);
        List<String> cycle = findCycle();
        if (cycle != null) {
            throw new ProjectBoardInvalidException("dependency cycle: " + String.join(" -> ", cycle)
                    + " - depend on specific tasks instead of whole groups to break it");
        }
    }

    private List<String> findCycle() {
        Map<String, Integer> color = new HashMap<>();
        for (String start : tasks.keySet()) {
            if (color.containsKey(start)) {
                continue;
            }
            Deque<String> path = new ArrayDeque<>();
            Deque<Integer> nextChild = new ArrayDeque<>();
            path.push(start);
            nextChild.push(0);
            color.put(start, 1);
            while (!path.isEmpty()) {
                String node = path.peek();
                int index = nextChild.pop();
                List<String> deps = resolvedDeps.get(node);
                if (index < deps.size()) {
                    nextChild.push(index + 1);
                    String dep = deps.get(index);
                    Integer depColor = color.get(dep);
                    if (depColor == null) {
                        color.put(dep, 1);
                        path.push(dep);
                        nextChild.push(0);
                    } else if (depColor == 1) {
                        List<String> cycle = new ArrayList<>();
                        for (String onPath : path) {
                            cycle.addFirst(onPath);
                            if (onPath.equals(dep)) {
                                break;
                            }
                        }
                        cycle.add(dep);
                        return cycle;
                    }
                } else {
                    color.put(node, 2);
                    path.pop();
                }
            }
        }
        return null;
    }

    private void computeStates() {
        for (Task task : tasks.values()) {
            State state = switch (status(task)) {
                case DONE -> State.DONE;
                case IN_PROGRESS -> State.IN_PROGRESS;
                case WAITING -> State.WAITING;
                case TODO -> resolvedDeps.get(task.key()).stream()
                        .allMatch(dep -> status(tasks.get(dep)) == Status.DONE) ? State.READY : State.BLOCKED;
            };
            states.put(task.key(), state);
        }
    }

    public List<TaskView> taskViews() {
        Map<String, List<String>> blocking = new HashMap<>();
        resolvedDeps.forEach((task, deps) -> deps.forEach(dep ->
                blocking.computeIfAbsent(dep, key -> new ArrayList<>()).add(task)));
        List<TaskView> views = new ArrayList<>();
        for (Task task : tasks.values()) {
            List<String> dependents = blocking.getOrDefault(task.key(), List.of());
            int unblocks = status(task) == Status.DONE ? 0 : (int) dependents.stream()
                    .filter(dependent -> status(tasks.get(dependent)) == Status.TODO)
                    .filter(dependent -> resolvedDeps.get(dependent).stream()
                            .allMatch(dep -> dep.equals(task.key()) || status(tasks.get(dep)) == Status.DONE))
                    .count();
            views.add(new TaskView(task.key(), task.title(), task.description(), task.group(), stageOf(task),
                    task.size(), points(task), status(task), states.get(task.key()), resolvedDeps.get(task.key()),
                    List.copyOf(dependents), unblocks, task.link(), task.note(), task.doneAt()));
        }
        return views;
    }

    public List<GroupView> groupViews() {
        List<GroupView> views = new ArrayList<>();
        for (Group group : groups.values()) {
            List<Task> members = tasks.values().stream().filter(task -> group.key().equals(task.group())).toList();
            Set<String> dependsOnGroups = new LinkedHashSet<>();
            for (Task member : members) {
                for (String dep : resolvedDeps.get(member.key())) {
                    String depGroup = tasks.get(dep).group();
                    if (depGroup != null && !depGroup.equals(group.key())) {
                        dependsOnGroups.add(depGroup);
                    }
                }
            }
            StateCounts counts = counts(members);
            views.add(new GroupView(group.key(), group.title(), group.description(), group.stage(),
                    rollup(counts), List.copyOf(dependsOnGroups), counts));
        }
        return views;
    }

    public BoardSummary summary(String title, java.time.Instant updatedAt) {
        StateCounts counts = counts(tasks.values());
        String currentStage = null;
        for (Stage stage : stages.values()) {
            boolean unfinished = tasks.values().stream()
                    .anyMatch(task -> stage.key().equals(stageOf(task)) && status(task) != Status.DONE);
            if (unfinished) {
                currentStage = stage.title();
                break;
            }
        }
        return new BoardSummary(title, counts.total(), counts.done(), counts.inProgress(), counts.waiting(),
                counts.ready(), counts.blocked(), counts.totalPoints(), counts.donePoints(), currentStage, updatedAt);
    }

    private StateCounts counts(Collection<Task> subset) {
        int done = 0, inProgress = 0, waiting = 0, ready = 0, blocked = 0, totalPoints = 0, donePoints = 0;
        for (Task task : subset) {
            totalPoints += points(task);
            switch (states.get(task.key())) {
                case DONE -> {
                    done++;
                    donePoints += points(task);
                }
                case IN_PROGRESS -> inProgress++;
                case WAITING -> waiting++;
                case READY -> ready++;
                case BLOCKED -> blocked++;
            }
        }
        return new StateCounts(subset.size(), done, inProgress, waiting, ready, blocked, totalPoints, donePoints);
    }

    /** A group is DONE when all of its tasks are; otherwise its most "active" member state wins. */
    private static State rollup(StateCounts counts) {
        if (counts.total() > 0 && counts.done() == counts.total()) {
            return State.DONE;
        }
        if (counts.inProgress() > 0) {
            return State.IN_PROGRESS;
        }
        if (counts.waiting() > 0) {
            return State.WAITING;
        }
        if (counts.ready() > 0) {
            return State.READY;
        }
        return counts.total() == 0 ? State.READY : State.BLOCKED;
    }

    private Integer stageIndex(Task task) {
        String stage = stageOf(task);
        return stage == null ? null : stageOrder.get(stage);
    }

    public Set<String> taskKeys() {
        return new HashSet<>(tasks.keySet());
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static void fail(List<String> problems) {
        if (!problems.isEmpty()) {
            throw new ProjectBoardInvalidException(String.join("; ", problems.stream().distinct().limit(20).toList()));
        }
    }
}
