package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.Grounding;

import java.util.List;

public interface GroundingRepository extends JpaRepository<Grounding, Long> {

    List<Grounding> findByDeviceId(Long deviceId);

    List<Grounding> findByNameContainingIgnoreCase(String fragment);
}
