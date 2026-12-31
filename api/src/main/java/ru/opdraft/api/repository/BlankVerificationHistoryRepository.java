package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.BlankVerificationHistoryEntity;

import java.util.List;

public interface BlankVerificationHistoryRepository
        extends JpaRepository<BlankVerificationHistoryEntity, Long> {

    List<BlankVerificationHistoryEntity> findByBlankIdOrderByVerifiedAtAscIdAsc(Long blankId);
}
