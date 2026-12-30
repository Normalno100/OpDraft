package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.TaskEntity;

public interface TaskRepository extends JpaRepository<TaskEntity, Long> {
}
