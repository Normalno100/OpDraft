package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.BlankEntity;

import java.util.List;
import java.util.Optional;

public interface BlankRepository extends JpaRepository<BlankEntity, Long> {

    Optional<BlankEntity> findByTaskId(Long taskId);

    List<BlankEntity> findByStatusOrderByCompletedAtDesc(String status);
}
