package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.BlankOperationEntity;

import java.util.List;

public interface BlankOperationRepository extends JpaRepository<BlankOperationEntity, Long> {

    List<BlankOperationEntity> findByBlankIdOrderBySequenceNoAsc(Long blankId);
}
