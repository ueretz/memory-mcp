package ru.iuribabalin.memorymcp.service;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.iuribabalin.memorymcp.dto.BoardProgress;
import ru.iuribabalin.memorymcp.dto.ProjectSummary;
import ru.iuribabalin.memorymcp.entity.ProjectBoard;
import ru.iuribabalin.memorymcp.repository.FolderRepository;
import ru.iuribabalin.memorymcp.repository.MemoryNodeRepository;
import ru.iuribabalin.memorymcp.repository.ProjectBoardRepository;
import ru.iuribabalin.memorymcp.repository.TaskRepository;
import ru.iuribabalin.memorymcp.repository.UsageEventRepository;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProjectService {

    private final MemoryNodeRepository nodeRepository;
    private final TaskRepository taskRepository;
    private final FolderRepository folderRepository;
    private final UsageEventRepository usageEventRepository;
    private final ProjectBoardRepository boardRepository;
    private final EntityManager entityManager;

    public ProjectService(MemoryNodeRepository nodeRepository, TaskRepository taskRepository,
                           FolderRepository folderRepository, UsageEventRepository usageEventRepository,
                           ProjectBoardRepository boardRepository, EntityManager entityManager) {
        this.nodeRepository = nodeRepository;
        this.taskRepository = taskRepository;
        this.folderRepository = folderRepository;
        this.usageEventRepository = usageEventRepository;
        this.boardRepository = boardRepository;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<ProjectSummary> list() {
        Map<String, ProjectBoard> boards = boardRepository.findAll().stream()
                .collect(Collectors.toMap(ProjectBoard::getProjectScope, Function.identity()));
        return nodeRepository.findAllProjectScopes().stream()
                .distinct()
                .sorted()
                .map(scope -> new ProjectSummary(
                        scope,
                        nodeRepository.countByProjectScopeAndTaskIsNull(scope),
                        taskRepository.countByProjectScope(scope),
                        boards.containsKey(scope) ? BoardProgress.of(boards.get(scope)) : null))
                .toList();
    }

    /**
     * A project is a derived projectScope value, not a row - deletes every Task with this scope
     * first (cascades away everything scoped to each one), then whatever common-scope (task-less)
     * data is left, then usage-event history and the project's board. Idempotent: an empty/nonexistent scope is a no-op,
     * not an error.
     *
     * <p>Clears the persistence context first: the derived {@code deleteBy...} repository methods
     * select-then-remove entities individually (relying on Postgres {@code ON DELETE CASCADE} for
     * the rest), and if an earlier operation in this same transaction left a task-scoped entity
     * (e.g. a MemoryNode) managed in-session, Hibernate's pre-flush check rejects the Task removal
     * as leaving a "transient reference" behind. Same pattern used in TaskDeleteCascadeTest.
     */
    @Transactional
    public void delete(String projectScope) {
        entityManager.clear();
        taskRepository.deleteByProjectScope(projectScope);
        nodeRepository.deleteByProjectScopeAndTaskIsNull(projectScope);
        folderRepository.deleteByProjectScopeAndTaskIsNull(projectScope);
        usageEventRepository.deleteByProjectScope(projectScope);
        boardRepository.findById(projectScope).ifPresent(boardRepository::delete);
    }
}
