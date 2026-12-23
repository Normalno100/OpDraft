package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import ru.opdraft.api.entity.Substation;

import java.util.List;

public interface SubstationRepository
        extends JpaRepository<Substation, Long>, JpaSpecificationExecutor<Substation> {

    List<Substation> findByNameContainingIgnoreCase(String fragment);
}
