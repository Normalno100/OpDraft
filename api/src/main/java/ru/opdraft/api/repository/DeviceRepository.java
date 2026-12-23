package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.Device;

import java.util.List;

public interface DeviceRepository extends JpaRepository<Device, Long> {

    List<Device> findByBayId(Long bayId);

    List<Device> findByNameContainingIgnoreCase(String fragment);
}
