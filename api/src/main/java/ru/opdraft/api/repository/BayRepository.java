package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.Bay;

import java.util.List;

public interface BayRepository extends JpaRepository<Bay, Long> {

    List<Bay> findBySubstationId(Long substationId);

    List<Bay> findByNameContainingIgnoreCase(String fragment);
}
