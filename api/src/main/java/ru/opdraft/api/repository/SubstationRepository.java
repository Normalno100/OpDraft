package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.Substation;

import java.util.List;

public interface SubstationRepository extends JpaRepository<Substation, Long> {

    List<Substation> findByNameContainingIgnoreCase(String fragment);
}
