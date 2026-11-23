package ru.iuribabalin.memorymcp.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.iuribabalin.memorymcp.entity.ProjectBoard;

public interface ProjectBoardRepository extends JpaRepository<ProjectBoard, String> {
}
