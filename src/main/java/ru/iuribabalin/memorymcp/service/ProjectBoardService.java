package ru.iuribabalin.memorymcp.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.iuribabalin.memorymcp.dto.ProjectBoardDetail;
import ru.iuribabalin.memorymcp.dto.SaveProjectBoardRequest;
import ru.iuribabalin.memorymcp.entity.ProjectBoard;
import ru.iuribabalin.memorymcp.repository.ProjectBoardRepository;

import java.time.Instant;
import java.util.Optional;

@Service
public class ProjectBoardService {

    private final ProjectBoardRepository repository;

    public ProjectBoardService(ProjectBoardRepository repository) {
        this.repository = repository;
    }

    /**
     * Upserts the project's board. HTML and progress are always replaced together, so the numbers on
     * the project card can't drift from the board they describe. Optional fields left out on an
     * update are cleared, not kept: a save is the whole board.
     */
    @Transactional
    public ProjectBoardDetail save(SaveProjectBoardRequest request) {
        String scope = requireText(request.projectScope(), "projectScope");
        String content = requireText(request.content(), "content");
        if (request.done() == null || request.total() == null) {
            throw new ProjectBoardInvalidException("done and total are required");
        }
        int done = request.done();
        int total = request.total();
        Integer inProgress = request.inProgress();
        if (done < 0 || total < 0 || (inProgress != null && inProgress < 0)) {
            throw new ProjectBoardInvalidException("done, total and inProgress must not be negative");
        }
        if (done + (inProgress == null ? 0 : inProgress) > total) {
            throw new ProjectBoardInvalidException(
                    "done + inProgress (" + (done + (inProgress == null ? 0 : inProgress)) + ") exceeds total (" + total + ")");
        }

        Instant now = Instant.now();
        ProjectBoard board = repository.findById(scope).orElseGet(() -> {
            ProjectBoard created = new ProjectBoard();
            created.setProjectScope(scope);
            created.setCreatedAt(now);
            return created;
        });
        board.setDescription(blankToNull(request.description()));
        board.setContent(content);
        board.setDone(done);
        board.setTotal(total);
        board.setInProgress(inProgress);
        board.setUnit(blankToNull(request.unit()));
        board.setStage(blankToNull(request.stage()));
        if (request.createdBy() != null && !request.createdBy().isBlank()) {
            board.setCreatedBy(request.createdBy());
        }
        board.setUpdatedAt(now);
        return ProjectBoardDetail.of(repository.save(board));
    }

    @Transactional(readOnly = true)
    public ProjectBoardDetail get(String projectScope) {
        return repository.findById(projectScope).map(ProjectBoardDetail::of)
                .orElseThrow(() -> new ProjectBoardNotFoundException(projectScope));
    }

    @Transactional(readOnly = true)
    public Optional<ProjectBoard> find(String projectScope) {
        return repository.findById(projectScope);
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

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ProjectBoardInvalidException(field + " is required");
        }
        return value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
