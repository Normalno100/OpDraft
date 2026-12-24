package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import ru.opdraft.api.entity.Device;

import java.util.List;
import java.util.Optional;

public interface DeviceRepository
        extends JpaRepository<Device, Long>, JpaSpecificationExecutor<Device> {

    List<Device> findByBayId(Long bayId);

    List<Device> findByBaySubstationId(Long substationId);

    List<Device> findByNameContainingIgnoreCase(String fragment);

    Optional<Device> findFirstByBayIdAndName(Long bayId, String name);
}
