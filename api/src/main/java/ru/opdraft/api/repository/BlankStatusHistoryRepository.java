package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.BlankStatusHistoryEntity;

import java.util.List;

public interface BlankStatusHistoryRepository extends JpaRepository<BlankStatusHistoryEntity, Long> {

    List<BlankStatusHistoryEntity> findByBlankIdOrderByChangedAtAscIdAsc(Long blankId);
}
