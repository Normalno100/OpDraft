package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import ru.opdraft.api.entity.Bay;

import java.util.List;
import java.util.Optional;

public interface BayRepository
        extends JpaRepository<Bay, Long>, JpaSpecificationExecutor<Bay> {

    List<Bay> findBySubstationId(Long substationId);

    List<Bay> findByNameContainingIgnoreCase(String fragment);

    Optional<Bay> findFirstBySubstationIdAndName(Long substationId, String name);
}
