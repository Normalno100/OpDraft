package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.Grounding;

import ru.opdraft.api.entity.GroundingType;

import java.util.List;
import java.util.Optional;

public interface GroundingRepository extends JpaRepository<Grounding, Long> {

    List<Grounding> findByDeviceId(Long deviceId);

    List<Grounding> findByDeviceBaySubstationId(Long substationId);

    List<Grounding> findByNameContainingIgnoreCase(String fragment);

    Optional<Grounding> findFirstByDeviceIdAndNameAndType(Long deviceId, String name, GroundingType type);
}
